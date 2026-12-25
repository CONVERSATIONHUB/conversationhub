package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppRole;
import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.DeletionRequest;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.DeletionStatus;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.repository.AppRoleRepository;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.DeletionRequestRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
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
    private final AppRoleRepository roleRepository;
    private final DeletionRequestRepository deletionRequestRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;
    private final ProviderRepository providerRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public UserAdminService(AppUserRepository userRepository,
                            AppRoleRepository roleRepository,
                            DeletionRequestRepository deletionRequestRepository,
                            InstitutionMembershipRepository institutionMembershipRepository,
                            ProviderRepository providerRepository,
                            CurrentUserService currentUserService,
                            AuditService auditService,
                            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.deletionRequestRepository = deletionRequestRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
        this.providerRepository = providerRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserAdminView> listUsers(String actorUsername, AccountType accountType) {
        requireAdmin(actorUsername);
        if (accountType == AccountType.INDEPENDENT_PROVIDER
                || accountType == AccountType.INSTITUTIONAL_PROVIDER) {
            return List.of();
        }
        return userRepository.findAll().stream()
                .filter(user -> accountType == null || user.getAccountType() == accountType)
                .filter(user -> user.getAccountType() != AccountType.INDEPENDENT_PROVIDER
                        && user.getAccountType() != AccountType.INSTITUTIONAL_PROVIDER)
                .map(user -> toView(user,
                        user.getInstitution() != null
                                || institutionMembershipRepository.existsByUser_IdAndActiveTrue(user.getId())))
                .toList();
    }

    public void assignRole(Long userId, AccountType accountType, String roleName, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        if (accountType == null) {
            throw new IllegalArgumentException("Account type is required");
        }
        if (roleName != null && !roleName.isBlank()
                && !accountType.name().equals(roleName.trim())) {
            throw new IllegalArgumentException("Platform role must match the account type");
        }
        AppUser user = requireUser(userId);
        if (user.getId().equals(actor.getId()) && accountType != actor.getAccountType()) {
            throw new ForbiddenException("Administrators cannot change their own account type");
        }
        validateAccountTypeTransition(user, accountType);
        AppRole role = roleRepository.findByName(accountType.name())
                .orElseThrow(() -> new IllegalStateException(
                        "Role is missing from the database: " + accountType.name()));
        user.setAccountType(accountType);
        user.setRole(role);
        userRepository.save(user);
        auditService.record(actor, "ROLE_ASSIGNED", "APP_USER", user.getId());
    }

    public void setActive(Long userId, boolean active, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        AppUser user = requireUser(userId);
        if (actor.getId().equals(user.getId()) && !active) {
            throw new ForbiddenException("Administrators cannot deactivate their own account");
        }
        user.setActive(active);
        if (user.getProvider() != null
                && (user.getAccountType() == AccountType.INDEPENDENT_PROVIDER
                || user.getAccountType() == AccountType.INSTITUTIONAL_PROVIDER)) {
            if (!active && user.getProvider().getLifecycleStatus() == ProviderLifecycleStatus.ACTIVE) {
                user.getProvider().setActive(false);
                user.getProvider().setLifecycleStatus(ProviderLifecycleStatus.INACTIVE);
            }
            if (user.getProvider().getLifecycleStatus() != ProviderLifecycleStatus.ACTIVE) {
                user.getProvider().setActive(false);
            }
            providerRepository.save(user.getProvider());
        }
        userRepository.save(user);
        auditService.record(actor, active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED",
                "APP_USER", user.getId());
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

    private AppUser requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
    }

    private DeletionRequest requireRequest(Long requestId) {
        return deletionRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Deletion request not found: " + requestId));
    }

    private UserAdminView toView(AppUser user, boolean institutionLinked) {
        return new UserAdminView(
                user.getId(),
                user.getAccountType(),
                user.getRole() == null ? null : user.getRole().getName(),
                user.isVerified(),
                user.isActive(),
                institutionLinked,
                user.getProvider() != null
        );
    }

    private AppUser requireAdmin(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return actor;
    }

    private void validateAccountTypeTransition(AppUser user, AccountType accountType) {
        if (accountType == AccountType.CENTER_MANAGER && user.getInstitution() == null) {
            throw new IllegalArgumentException("A manager account must be linked to an institution");
        }
        if (accountType == AccountType.INDEPENDENT_PROVIDER
                && (user.getProvider() == null || user.getProvider().getInstitution() != null)) {
            throw new IllegalArgumentException("An independent-provider account requires an independent provider");
        }
        if (accountType == AccountType.INSTITUTIONAL_PROVIDER
                && (user.getProvider() == null || user.getProvider().getInstitution() == null)) {
            throw new IllegalArgumentException("An institutional-provider account requires an institutional provider");
        }
        if (user.getProvider() != null
                && accountType != AccountType.INDEPENDENT_PROVIDER
                && accountType != AccountType.INSTITUTIONAL_PROVIDER) {
            throw new IllegalArgumentException("Remove the provider association before changing its account type");
        }
        if (user.getInstitution() != null && accountType != AccountType.CENTER_MANAGER) {
            throw new IllegalArgumentException("Remove the institution association before changing its account type");
        }
    }
}
