package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.DeletionRequest;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.DeletionStatus;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.DeletionRequestRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.web.dto.AdminDeletionRequestView;
import com.example.conversationHub.web.dto.UserAdminView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Main-administrator user management and deletion review (FR-2.8, FR-2.11, NFR-5.5). */
@Service
@Transactional
public class UserAdminService {

    private final AppUserRepository userRepository;
    private final DeletionRequestRepository deletionRequestRepository;
    private final ProviderRepository providerRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public UserAdminService(AppUserRepository userRepository,
                            DeletionRequestRepository deletionRequestRepository,
                            ProviderRepository providerRepository,
                            CurrentUserService currentUserService,
                            AuditService auditService,
                            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.deletionRequestRepository = deletionRequestRepository;
        this.providerRepository = providerRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserAdminView> listUsers(String actorUsername, AccountType accountType) {
        requireAdmin(actorUsername);
        // Main Admin has no account-browsing capability, including for institution managers.
        // Keep the endpoint contract for older clients while returning no individual records.
        return List.of();
    }

    public void assignRole(Long userId, AccountType accountType, String roleName, String actorUsername) {
        requireAdmin(actorUsername);
        throw new ForbiddenException("Main Administration cannot manage individual account roles");
    }

    public void setActive(Long userId, boolean active, String actorUsername) {
        requireAdmin(actorUsername);
        throw new ForbiddenException("Main Administration cannot manage individual account status");
    }

    @Transactional(readOnly = true)
    public List<AdminDeletionRequestView> listDeletionRequests(String actorUsername) {
        requireAdmin(actorUsername);
        return deletionRequestRepository.findAll().stream()
                .map(request -> new AdminDeletionRequestView(
                        request.getId(),
                        request.getUser().getId(),
                        request.getStatus().name(),
                        request.getRequestedAt(),
                        request.getResolvedAt()))
                .toList();
    }

    public void rejectDeletionRequest(Long requestId, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        DeletionRequest request = requireRequest(requestId);
        if (request.getStatus() != DeletionStatus.PENDING) {
            throw new IllegalStateException("Deletion request has already been resolved");
        }
        request.setStatus(DeletionStatus.REJECTED);
        request.setResolvedAt(LocalDateTime.now());
        request.setResolvedBy(actor);
        deletionRequestRepository.save(request);
        auditService.record(actor, "DELETION_REJECTED", "DELETION_REQUEST", request.getId());
    }

    /** Approves a request, anonymising the account while keeping its booking history. */
    public void approveDeletionRequest(Long requestId, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        DeletionRequest request = requireRequest(requestId);
        if (request.getStatus() != DeletionStatus.PENDING) {
            throw new IllegalStateException("Deletion request has already been resolved");
        }
        AppUser user = request.getUser();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        user.setName("Deleted User");
        user.setPhone("del-" + user.getId() + "-" + suffix);
        user.setEmail("deleted-" + user.getId() + "-" + suffix + "@invalid.local");
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setVerified(false);
        user.setActive(false);
        user.setConsentGiven(false);
        user.setConsentAt(null);
        if (user.getProvider() != null) {
            user.getProvider().setActive(false);
            user.getProvider().setLifecycleStatus(ProviderLifecycleStatus.INACTIVE);
            providerRepository.save(user.getProvider());
        }
        userRepository.save(user);

        request.setStatus(DeletionStatus.APPROVED);
        request.setResolvedAt(LocalDateTime.now());
        request.setResolvedBy(actor);
        deletionRequestRepository.save(request);
        auditService.record(actor, "ACCOUNT_ANONYMISED", "APP_USER", user.getId());
        auditService.record(actor, "DELETION_APPROVED", "DELETION_REQUEST", request.getId());
    }

    private DeletionRequest requireRequest(Long requestId) {
        return deletionRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Deletion request not found: " + requestId));
    }

    private AppUser requireAdmin(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return actor;
    }

}
