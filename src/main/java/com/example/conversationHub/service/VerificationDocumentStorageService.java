package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ProviderVerificationDocument;
import com.example.conversationHub.domain.VerificationRecord;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ProviderVerificationDocumentRepository;
import com.example.conversationHub.repository.VerificationRecordRepository;
import com.example.conversationHub.web.dto.VerificationDocumentView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Secure local storage for provider verification evidence outside the static webroot.
 * Files are validated by extension, declared MIME type, magic bytes, and size, stored under
 * UUID keys, and served only through authenticated download endpoints.
 */
@Service
@Transactional
public class VerificationDocumentStorageService {

    public static final long MAX_FILE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf", "image/png", "image/jpeg");

    private final Path storageRoot;
    private final ProviderVerificationDocumentRepository documentRepository;
    private final ProviderRepository providerRepository;
    private final VerificationRecordRepository verificationRecordRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public VerificationDocumentStorageService(
            @Value("${app.storage.verification-dir:./data/verification-documents}") String storageDir,
            ProviderVerificationDocumentRepository documentRepository,
            ProviderRepository providerRepository,
            VerificationRecordRepository verificationRecordRepository,
            CurrentUserService currentUserService,
            AuditService auditService) {
        this.storageRoot = Paths.get(storageDir).toAbsolutePath().normalize();
        this.documentRepository = documentRepository;
        this.providerRepository = providerRepository;
        this.verificationRecordRepository = verificationRecordRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    public VerificationDocumentView uploadOwnDocument(String username, MultipartFile file) {
        AppUser actor = currentUserService.require(username);
        Provider provider = requireOwnIndependentProvider(actor);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select a verification document to upload");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("Verification document must not exceed 5 MB");
        }

        String originalName = sanitizeFilename(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        String declaredType = file.getContentType() == null
                ? "" : file.getContentType().trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(declaredType)) {
            throw new IllegalArgumentException("Only PDF, PNG, and JPEG verification documents are allowed");
        }

        String canonicalType = validateMagicBytesAndResolveType(file, extension, declaredType);
        String storageKey = UUID.randomUUID() + extension;
        Path target = resolveSafePath(storageKey);

        try {
            Files.createDirectories(storageRoot);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not store verification document", ex);
        }

        VerificationRecord latestRecord = verificationRecordRepository
                .findTopByProviderIdOrderByIdDesc(provider.getId()).orElse(null);

        ProviderVerificationDocument document = new ProviderVerificationDocument();
        document.setProvider(provider);
        document.setVerificationRecord(latestRecord);
        document.setOriginalFilename(originalName);
        document.setStorageKey(storageKey);
        document.setContentType(canonicalType);
        document.setSizeBytes(file.getSize());
        document.setUploadedBy(actor);
        ProviderVerificationDocument saved = documentRepository.save(document);

        if (latestRecord != null && !StringUtils.hasText(latestRecord.getDocumentReference())) {
            latestRecord.setDocumentReference(originalName);
            verificationRecordRepository.save(latestRecord);
        }
        auditService.record(actor, "VERIFICATION_DOCUMENT_UPLOADED", "PROVIDER", provider.getId());
        return VerificationDocumentView.from(saved);
    }

    @Transactional(readOnly = true)
    public List<VerificationDocumentView> listOwnDocuments(String username) {
        AppUser actor = currentUserService.require(username);
        Provider provider = requireOwnIndependentProvider(actor);
        return documentRepository.findByProviderIdOrderByUploadedAtDesc(provider.getId()).stream()
                .map(VerificationDocumentView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public LoadedDocument loadOwnDocument(String username, Long documentId) {
        AppUser actor = currentUserService.require(username);
        Provider provider = requireOwnIndependentProvider(actor);
        ProviderVerificationDocument doc = documentRepository.findByIdAndProviderId(documentId, provider.getId())
                .orElseThrow(() -> new IllegalArgumentException("Verification document not found"));
        return new LoadedDocument(doc, loadResource(doc.getStorageKey()));
    }

    @Transactional(readOnly = true)
    public List<VerificationDocumentView> listDocumentsForAdminReview(Long providerId, String username) {
        requireAdminPendingReview(providerId, username);
        return documentRepository.findByProviderIdOrderByUploadedAtDesc(providerId).stream()
                .map(VerificationDocumentView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public LoadedDocument loadDocumentForAdminReview(Long providerId, Long documentId, String username) {
        AppUser admin = requireAdminPendingReview(providerId, username);
        ProviderVerificationDocument doc = documentRepository.findByIdAndProviderId(documentId, providerId)
                .orElseThrow(() -> new IllegalArgumentException("Verification document not found"));
        auditService.record(admin, "VERIFICATION_DOCUMENT_VIEWED", "PROVIDER", providerId);
        return new LoadedDocument(doc, loadResource(doc.getStorageKey()));
    }

    private AppUser requireAdminPendingReview(Long providerId, String username) {
        AppUser admin = currentUserService.require(username);
        if (admin.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        throw new ForbiddenException(
                "Main Administration is not authorized to access confidential provider verification documents");
    }

    private Provider requireOwnIndependentProvider(AppUser actor) {
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Only independent providers can manage verification documents here");
        }
        return providerRepository.findByUserId(actor.getId())
                .filter(provider -> provider.getInstitution() == null)
                .orElseThrow(() -> new IllegalArgumentException("No independent provider profile found"));
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")
                || storageKey.contains("/") || storageKey.contains("\\")) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        Path resolved = storageRoot.resolve(storageKey).normalize();
        if (!resolved.startsWith(storageRoot)) {
            throw new ForbiddenException("Invalid document path");
        }
        return resolved;
    }

    private Resource loadResource(String storageKey) {
        Path file = resolveSafePath(storageKey);
        if (!Files.exists(file) || !Files.isRegularFile(file)) {
            throw new IllegalArgumentException("Verification document file is missing");
        }
        try {
            return new UrlResource(file.toUri());
        } catch (MalformedURLException ex) {
            throw new IllegalStateException("Could not load verification document", ex);
        }
    }

    private String sanitizeFilename(String raw) {
        String base = raw == null ? "document" : Paths.get(raw).getFileName().toString();
        String cleaned = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (cleaned.length() > 180) {
            String ext = extensionOf(cleaned);
            cleaned = cleaned.substring(0, Math.max(1, 180 - ext.length())) + ext;
        }
        return cleaned;
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        String ext = dot >= 0 ? filename.substring(dot).toLowerCase(Locale.ROOT) : "";
        if (!Set.of(".pdf", ".png", ".jpg", ".jpeg").contains(ext)) {
            throw new IllegalArgumentException("Only .pdf, .png, .jpg, and .jpeg files are allowed");
        }
        return ext;
    }

    private String validateMagicBytesAndResolveType(MultipartFile file, String extension, String declaredType) {
        byte[] header = new byte[8];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read uploaded file", ex);
        }
        if (read < 4) {
            throw new IllegalArgumentException("Uploaded file is invalid or corrupted");
        }
        boolean isPdf = header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F';
        boolean isPng = read >= 8 && (header[0] & 0xFF) == 0x89 && header[1] == 'P'
                && header[2] == 'N' && header[3] == 'G';
        boolean isJpeg = (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF;

        if (isPdf && ".pdf".equals(extension) && "application/pdf".equals(declaredType)) {
            return "application/pdf";
        }
        if (isPng && ".png".equals(extension) && "image/png".equals(declaredType)) {
            return "image/png";
        }
        if (isJpeg && (".jpg".equals(extension) || ".jpeg".equals(extension))
                && "image/jpeg".equals(declaredType)) {
            return "image/jpeg";
        }
        throw new IllegalArgumentException("File content does not match the declared document type");
    }

    public record LoadedDocument(ProviderVerificationDocument metadata, Resource resource) {
    }
}
