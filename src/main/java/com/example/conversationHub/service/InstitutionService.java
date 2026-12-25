package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.InstitutionServiceCategory;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionServiceCategoryRepository;
import com.example.conversationHub.repository.AuditLogRepository;
import com.example.conversationHub.domain.AuditLog;
import com.example.conversationHub.web.dto.InstitutionDecisionHistoryView;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.InstitutionView;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.InstitutionRegistrationResult;
import com.example.conversationHub.web.exception.ForbiddenException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@Transactional
public class InstitutionService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9+()\\-\\s]{7,30}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final InstitutionRepository institutionRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final InstitutionServiceCategoryRepository serviceCategoryRepository;
    private final AccountService accountService;
    private final InstitutionRoleService roleService;
    private final InstitutionAccessService accessService;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;
    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public InstitutionService(InstitutionRepository institutionRepository,
                              InstitutionMembershipRepository membershipRepository,
                              InstitutionServiceCategoryRepository serviceCategoryRepository,
                              AccountService accountService,
                              InstitutionRoleService roleService,
                              InstitutionAccessService accessService,
                              AuditService auditService,
                              CurrentUserService currentUserService,
                              AuditLogRepository auditLogRepository,
                              ObjectMapper objectMapper) {
        this.institutionRepository = institutionRepository;
        this.membershipRepository = membershipRepository;
        this.serviceCategoryRepository = serviceCategoryRepository;
        this.accountService = accountService;
        this.roleService = roleService;
        this.accessService = accessService;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    /** Compatibility entry point; authorization remains enforced from the persisted identity. */
    public Long registerInstitution(RegisterInstitutionRequest request) {
        return registerInstitution(request, authenticatedUsername());
    }

    public Long registerInstitution(RegisterInstitutionRequest request, String username) {
        return registerInstitutionWithTemporaryCredential(request, username).institutionId();
    }

    public InstitutionRegistrationResult registerInstitutionWithTemporaryCredential(
            RegisterInstitutionRequest request, String username) {
        AppUser admin = requireAdmin(username);
        if (request == null || request.institution() == null) {
            throw new IllegalArgumentException("Institution details are required");
        }
        InstitutionRequest details = request.institution();
        Set<ServiceCategory> serviceCategories = details.serviceCategories();
        if (serviceCategories == null || serviceCategories.isEmpty()) {
            throw new IllegalArgumentException("At least one service category is required");
        }
        requireText(details.name(), "Institution name is required");
        if (details.type() == null) {
            throw new IllegalArgumentException("Institution type is required");
        }
        requireText(details.country(), "Country is required");
        requireText(details.region(), "Region is required");
        requireText(details.location(), "District / City is required");
        requireText(details.contactAddress(), "Physical address is required");
        requireText(details.contactPhone(), "Contact phone is required");
        if (!PHONE_PATTERN.matcher(details.contactPhone().trim()).matches()) {
            throw new IllegalArgumentException("Contact phone number format is invalid");
        }
        if (details.contactEmail() != null && !details.contactEmail().isBlank()
                && !EMAIL_PATTERN.matcher(details.contactEmail().trim()).matches()) {
            throw new IllegalArgumentException("Contact email format is invalid");
        }
        requireText(request.managerName(), "Manager name is required");
        requireText(request.managerPhone(), "Manager phone number is required");
        if (!PHONE_PATTERN.matcher(request.managerPhone().trim()).matches()) {
            throw new IllegalArgumentException("Manager phone number format is invalid");
        }
        if (request.managerEmail() != null && !request.managerEmail().isBlank()
                && !EMAIL_PATTERN.matcher(request.managerEmail().trim()).matches()) {
            throw new IllegalArgumentException("Manager email format is invalid");
        }
        if (request.languageCode() == null) {
            throw new IllegalArgumentException("Preferred language is required");
        }
        requireMaxLength(details.name(), 200, "Institution name");
        requireMaxLength(details.country(), 100, "Country");
        requireMaxLength(details.region(), 100, "Region");
        requireMaxLength(details.location(), 200, "District / City");
        requireMaxLength(details.contactAddress(), 255, "Physical address");
        requireMaxLength(details.contactPhone(), 30, "Contact phone");
        requireMaxLength(details.contactEmail(), 150, "Contact email");
        requireMaxLength(request.managerName(), 150, "Manager name");
        requireMaxLength(request.managerPhone(), 30, "Manager phone");
        requireMaxLength(request.managerEmail(), 150, "Manager email");
        String temporaryPassword = generateTemporaryPassword();

        Institution institution = new Institution();
        institution.setName(details.name());
        institution.setType(details.type());
        institution.setLocation(details.location());
        institution.setCountry(details.country());
        institution.setRegion(details.region());
        institution.setContactPhone(details.contactPhone());
        institution.setContactEmail(details.contactEmail());
        institution.setContactAddress(details.contactAddress());
        institution.setStatus(InstitutionStatus.ACTIVE);
        institution.setRegisteredBy(admin);
        Institution saved = institutionRepository.save(institution);

        AppUser manager = accountService.createUser(
                request.managerName(),
                request.managerPhone(),
                request.managerEmail(),
                temporaryPassword,
                AccountType.CENTER_MANAGER,
                "CENTER_MANAGER",
                request.languageCode(),
                saved,
                true
        );
        manager.setMustChangePassword(true);

        saved.setManager(manager);
        institutionRepository.save(saved);
        for (ServiceCategory category : serviceCategories) {
            InstitutionServiceCategory institutionCategory = new InstitutionServiceCategory();
            institutionCategory.setInstitution(saved);
            institutionCategory.setCategory(category);
            serviceCategoryRepository.save(institutionCategory);
        }
        roleService.ensureDefaultRoles(saved, manager);
        ensureManagerMembership(saved, manager);
        auditService.recordInstitution(admin, saved, "INSTITUTION_REGISTERED",
                "INSTITUTION", saved.getId(), Map.of(
                        "status", saved.getStatus().name(),
                        "registeredByUserId", admin.getId(),
                        "primaryManagerUserId", manager.getId(),
                        "serviceCategories", serviceCategories.stream().map(Enum::name).sorted().toList()));
        return new InstitutionRegistrationResult(saved.getId(), manager.getPhone(), temporaryPassword);
    }

    /** FR-2.5: manager-scoped update of the institution account details. */
    public void updateInstitution(Long institutionId, String username, InstitutionRequest request) {
        AppUser actor = currentUserService.require(username);
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        accessService.require(institutionId, username, InstitutionPermission.INSTITUTION_PROFILE_MANAGE);

        if (request.name() != null) {
            institution.setName(request.name());
        }
        if (request.type() != null) {
            institution.setType(request.type());
        }
        if (request.location() != null) {
            institution.setLocation(request.location());
        }
        if (request.country() != null) {
            institution.setCountry(request.country());
        }
        if (request.region() != null) {
            institution.setRegion(request.region());
        }
        if (request.contactPhone() != null) {
            institution.setContactPhone(request.contactPhone());
        }
        if (request.contactEmail() != null) {
            institution.setContactEmail(request.contactEmail());
        }
        if (request.contactAddress() != null) {
            institution.setContactAddress(request.contactAddress());
        }
        institutionRepository.save(institution);
        if (request.serviceCategories() != null) {
            serviceCategoryRepository.deleteByInstitution_Id(institutionId);
            for (ServiceCategory category : request.serviceCategories()) {
                InstitutionServiceCategory institutionCategory = new InstitutionServiceCategory();
                institutionCategory.setInstitution(institution);
                institutionCategory.setCategory(category);
                serviceCategoryRepository.save(institutionCategory);
            }
        }
        auditService.recordInstitution(actor, institution, "INSTITUTION_UPDATED",
                "INSTITUTION", institution.getId(),
                Map.of("updatedFields", List.of("profile", "serviceCategories")));
    }

    @Transactional(readOnly = true)
    public List<InstitutionView> listByStatus(InstitutionStatus status, String username) {
        requireAdmin(username);
        return institutionRepository.findByStatus(status).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InstitutionView> listAllForAdmin(String username) {
        requireAdmin(username);
        return institutionRepository.findAll().stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InstitutionView> listOperationalForAdmin(String username) {
        requireAdmin(username);
        return institutionRepository.findByStatusIn(List.of(
                        InstitutionStatus.ACTIVE, InstitutionStatus.APPROVED))
                .stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public List<InstitutionDecisionHistoryView> decisionHistory(Long institutionId, String username) {
        requireAdmin(username);
        if (!institutionRepository.existsById(institutionId)) {
            throw new IllegalArgumentException("Institution not found");
        }
        return auditLogRepository.findByEntityTypeAndEntityIdOrderByPerformedAtDesc(
                        "INSTITUTION", institutionId).stream()
                .map(this::toDecisionHistoryView)
                .toList();
    }

    private InstitutionDecisionHistoryView toDecisionHistoryView(AuditLog log) {
        String reason = null;
        if (log.getDetails() != null) {
            try {
                reason = objectMapper.readTree(log.getDetails()).path("reason").asText(null);
            } catch (JacksonException e) {
                throw new IllegalStateException("Could not read institution audit details", e);
            }
        }
        return new InstitutionDecisionHistoryView(
                log.getId(),
                log.getAction(),
                log.getUser() == null ? null : log.getUser().getId(),
                reason,
                log.getPerformedAt());
    }

    public void changeStatus(Long institutionId, InstitutionStatus status, String username) {
        changeStatus(institutionId, status, username, null);
    }

    public void changeStatus(Long institutionId, InstitutionStatus status, String username,
                             String reason) {
        if (status != InstitutionStatus.ACTIVE && status != InstitutionStatus.SUSPENDED) {
            throw new IllegalArgumentException("Institution status must be ACTIVE or SUSPENDED");
        }
        changeStatus(institutionId, status, username, "INSTITUTION_STATUS_CHANGED", reason);
    }

    /** Partial Main Admin deletion can suspend an institution without requiring a reason. */
    public void suspendForAdminDeletion(Long institutionId, String username, String reason) {
        AppUser admin = requireAdmin(username);
        String normalizedReason = reason == null ? null : reason.trim();
        if (normalizedReason != null && normalizedReason.length() > 1000) {
            throw new IllegalArgumentException("Reason must not exceed 1000 characters");
        }
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        InstitutionStatus previousStatus = institution.getStatus();
        institution.setStatus(InstitutionStatus.SUSPENDED);
        institutionRepository.save(institution);
        Map<String, Object> details = new java.util.LinkedHashMap<>();
        details.put("previousStatus", previousStatus.name());
        details.put("status", InstitutionStatus.SUSPENDED.name());
        if (normalizedReason != null && !normalizedReason.isBlank()) {
            details.put("reason", normalizedReason);
        }
        auditService.recordInstitution(admin, institution, "INSTITUTION_PARTIALLY_DELETED",
                "INSTITUTION", institution.getId(), details);
    }

    private void changeStatus(Long institutionId, InstitutionStatus status,
                              String username, String action, String reason) {
        reason = reason == null ? null : reason.trim();
        if (reason != null && reason.length() > 1000) {
            throw new IllegalArgumentException("Decision reason must not exceed 1000 characters");
        }
        AppUser admin = requireAdmin(username);
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));

        InstitutionStatus previousStatus = institution.getStatus();
        institution.setStatus(status);
        institutionRepository.save(institution);
        Map<String, Object> details = new java.util.LinkedHashMap<>();
        details.put("previousStatus", previousStatus.name());
        details.put("status", status.name());
        if (reason != null && !reason.isBlank()) {
            details.put("reason", reason);
        }
        auditService.recordInstitution(admin, institution, action,
                "INSTITUTION", institution.getId(), details);
    }

    @Transactional
    public void transferPrimaryManager(Long institutionId, Long targetUserId, String username) {
        AppUser actor = currentUserService.require(username);
        Institution institution = institutionRepository.findByIdForUpdate(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        if (!institution.getStatus().isOperational()) {
            throw new ForbiddenException("Only an active institution can transfer its manager");
        }
        if (institution.getManager() == null
                || !institution.getManager().getId().equals(actor.getId())) {
            throw new ForbiddenException("Only the Primary Institution Manager can transfer authority");
        }
        if (targetUserId == null || targetUserId.equals(actor.getId())) {
            throw new IllegalArgumentException("Choose a different existing manager");
        }

        InstitutionMembership target = membershipRepository
                .findByInstitution_IdAndUser_IdForUpdate(institutionId, targetUserId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "The selected user is not an institution member"));
        if (!target.isActive() || target.getRole() == null || !target.getRole().isActive()
                || !InstitutionRole.SYSTEM_MANAGER.equals(target.getRole().getSystemKey())
                || !target.getUser().isActive() || !target.getUser().isVerified()
                || target.getUser().getAccountType() == AccountType.MAIN_ADMIN) {
            throw new IllegalArgumentException(
                    "The selected user must be an active member with the Manager role");
        }

        InstitutionMembership previous = membershipRepository
                .findByInstitution_IdAndUser_IdForUpdate(institutionId, actor.getId())
                .orElse(null);
        InstitutionRole officerRole = roleService.defaultRole(
                institutionId, InstitutionRole.SYSTEM_OFFICER);
        institution.setManager(target.getUser());
        institutionRepository.save(institution);
        if (previous != null && previous.isActive()) {
            previous.setRole(officerRole);
            membershipRepository.save(previous);
        }
        auditService.recordInstitution(actor, institution, "PRIMARY_MANAGER_TRANSFERRED",
                "INSTITUTION", institutionId,
                Map.of("previousManagerUserId", actor.getId(),
                        "newManagerUserId", targetUserId));
    }

    private String authenticatedUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return authentication.getName();
    }

    private AppUser requireAdmin(String username) {
        if (username == null || username.isBlank()) {
            throw new ForbiddenException("Main administrator access is required");
        }
        AppUser user = currentUserService.require(username);
        if (user.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return user;
    }

    private void ensureManagerMembership(Institution institution, AppUser manager) {
        if (manager == null) {
            return;
        }
        InstitutionRole managerRole = roleService.defaultRole(institution.getId(),
                InstitutionRole.SYSTEM_MANAGER);
        InstitutionMembership membership = membershipRepository
                .findByInstitution_IdAndUser_Id(institution.getId(), manager.getId())
                .orElseGet(InstitutionMembership::new);
        membership.setInstitution(institution);
        membership.setUser(manager);
        membership.setRole(managerRole);
        membership.setActive(true);
        membershipRepository.save(membership);
    }

    private String generateTemporaryPassword() {
        byte[] random = new byte[24];
        SECURE_RANDOM.nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private InstitutionView toView(Institution institution) {
        return new InstitutionView(
                institution.getId(),
                institution.getName(),
                institution.getType(),
                institution.getLocation(),
                institution.getCountry(),
                institution.getRegion(),
                institution.getStatus(),
                institution.getManager() == null ? null : institution.getManager().getName(),
                institution.getContactPhone(),
                institution.getContactEmail(),
                institution.getContactAddress()
        );
    }

    private static void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static void requireMaxLength(String value, int maxLength, String label) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(label + " must not exceed " + maxLength + " characters");
        }
    }
}
