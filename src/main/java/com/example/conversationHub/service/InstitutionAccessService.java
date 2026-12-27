package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionStaffProviderRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Single enforcement point for institution-scoped access.
 *
 * <p>Platform authority ({@code MAIN_ADMIN}) is deliberately not a bypass here. Institution
 * staff must hold a membership in the target institution and the required permission on the
 * membership's role. This is what prevents one institution from exercising authority inside
 * another (FR-2.2, FR-2.4, FR-2.10).</p>
 */
@Service
@Transactional(readOnly = true)
public class InstitutionAccessService {

    /**
     * Permissions that allow an institution member to list their institution's providers.
     * Shared by the provider listing service and the frontend visibility policy.
     */
    public static final Set<InstitutionPermission> PROVIDER_LIST_PERMISSIONS = EnumSet.of(
            InstitutionPermission.PROVIDER_MANAGE,
            InstitutionPermission.PROVIDER_VERIFY,
            InstitutionPermission.SCHEDULE_MANAGE_ALL,
            InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED,
            InstitutionPermission.REPORT_VIEW);

    private static final Set<InstitutionPermission> INSTITUTION_MANAGER_PERMISSIONS = EnumSet.of(
            InstitutionPermission.INSTITUTION_PROFILE_MANAGE,
            InstitutionPermission.ROLE_MANAGE,
            InstitutionPermission.STAFF_MANAGE,
            InstitutionPermission.PROVIDER_MANAGE,
            InstitutionPermission.PROVIDER_VERIFY,
            InstitutionPermission.SCHEDULE_MANAGE_ALL,
            InstitutionPermission.REPORT_VIEW,
            InstitutionPermission.REPORT_EXPORT,
            InstitutionPermission.AUDIT_VIEW);

    private final InstitutionRepository institutionRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final InstitutionStaffProviderRepository staffProviderRepository;
    private final ProviderRepository providerRepository;
    private final CurrentUserService currentUserService;

    public InstitutionAccessService(InstitutionRepository institutionRepository,
                                    InstitutionMembershipRepository membershipRepository,
                                    InstitutionStaffProviderRepository staffProviderRepository,
                                    ProviderRepository providerRepository,
                                    CurrentUserService currentUserService) {
        this.institutionRepository = institutionRepository;
        this.membershipRepository = membershipRepository;
        this.staffProviderRepository = staffProviderRepository;
        this.providerRepository = providerRepository;
        this.currentUserService = currentUserService;
    }

    public AppUser requireUser(String username) {
        if (username == null || username.isBlank()) {
            throw new ForbiddenException("Authentication is required");
        }
        return currentUserService.require(username);
    }

    public Institution requireInstitution(Long institutionId) {
        if (institutionId == null) {
            throw new IllegalArgumentException("Institution id is required");
        }
        return institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
    }

    public InstitutionMembership findMembership(Long institutionId, Long userId) {
        if (institutionId == null || userId == null) {
            return null;
        }
        return membershipRepository.findByInstitution_IdAndUser_Id(institutionId, userId)
                .orElse(null);
    }

    public InstitutionMembership requireMembership(Long institutionId, String username) {
        AppUser user = requireUser(username);
        if (isMainAdmin(user)) {
            throw new ForbiddenException("Main administrators cannot use institution operations");
        }
        Institution institution = requireInstitution(institutionId);
        if (!institution.getStatus().isOperational()) {
            throw new ForbiddenException("Institution is not approved");
        }
        if (!user.isActive() || !user.isVerified()) {
            throw new ForbiddenException("The account is not active and verified");
        }
        InstitutionMembership membership = findMembership(institutionId, user.getId());
        if (membership == null || !membership.isActive()) {
            throw new ForbiddenException("Institution membership is required");
        }
        if (membership.getRole() == null || !membership.getRole().isActive()) {
            throw new ForbiddenException("Institution role is not active");
        }
        return membership;
    }

    public void require(Long institutionId, String username, InstitutionPermission permission) {
        InstitutionMembership membership = requireMembership(institutionId, username);
        if (!permissions(membership).contains(permission)) {
            throw new ForbiddenException("Permission is required: " + permission.name());
        }
    }

    public void requireAny(Long institutionId, String username, InstitutionPermission... permissions) {
        InstitutionMembership membership = requireMembership(institutionId, username);
        Set<InstitutionPermission> granted = permissions(membership);
        for (InstitutionPermission permission : permissions) {
            if (granted.contains(permission)) {
                return;
            }
        }
        throw new ForbiddenException("Institution permission is required");
    }

    public boolean hasPermission(Long institutionId, AppUser user, InstitutionPermission permission) {
        if (user == null || isMainAdmin(user)) {
            return false;
        }
        Institution institution = institutionRepository.findById(institutionId).orElse(null);
        if (institution == null || !institution.getStatus().isOperational()
                || !user.isActive() || !user.isVerified()) {
            return false;
        }
        InstitutionMembership membership = findMembership(institutionId, user.getId());
        return membership != null && membership.isActive()
                && membership.getRole() != null && membership.getRole().isActive()
                && permissions(membership).contains(permission);
    }

    public Set<InstitutionPermission> permissionsOf(Long institutionId, AppUser user) {
        if (isMainAdmin(user)) {
            return Set.of();
        }
        InstitutionMembership membership = findMembership(institutionId, user.getId());
        return isUsableMembership(membership) ? permissions(membership) : Set.of();
    }

    public Set<InstitutionPermission> permissions(InstitutionMembership membership) {
        if (membership == null || membership.getRole() == null
                || !membership.isActive() || !membership.getRole().isActive()
                || membership.getRole().getPermissions() == null) {
            return Set.of();
        }
        Set<InstitutionPermission> granted = membership.getRole().getPermissions();
        if (membership.getUser() != null
                && membership.getUser().getAccountType() == AccountType.INSTITUTIONAL_PROVIDER) {
            return granted.stream()
                    .filter(permission -> !INSTITUTION_MANAGER_PERMISSIONS.contains(permission))
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
        return granted;
    }

    public boolean isOwnerManager(Long institutionId, AppUser user) {
        if (institutionId == null || user == null || isMainAdmin(user)) {
            return false;
        }
        Institution institution = institutionRepository.findById(institutionId).orElse(null);
        return institution != null
                && institution.getManager() != null
                && Objects.equals(institution.getManager().getId(), user.getId());
    }

    public boolean isMainAdmin(AppUser user) {
        return user != null && user.getAccountType() == AccountType.MAIN_ADMIN;
    }

    public AppUser requireMainAdmin(String username) {
        AppUser user = requireUser(username);
        if (!isMainAdmin(user)) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return user;
    }

    public List<InstitutionMembership> activeMemberships(AppUser user) {
        return membershipRepository.findByUser_IdAndActiveTrue(user.getId());
    }

    /** Active memberships in approved institutions with an active role: the effective backend role. */
    public List<InstitutionMembership> usableMemberships(AppUser user) {
        if (user == null) {
            return List.of();
        }
        return activeMemberships(user).stream()
                .filter(this::isUsableMembership)
                .toList();
    }

    public boolean isUsableMembership(InstitutionMembership membership) {
        return membership != null
                && membership.isActive()
                && membership.getInstitution() != null
                && membership.getInstitution().getStatus().isOperational()
                && membership.getUser() != null
                && membership.getUser().isActive()
                && membership.getUser().isVerified()
                && membership.getRole() != null
                && membership.getRole().isActive();
    }

    /**
     * Provider access is scoped by the member's schedule scope. A member may always access their
     * own provider profile; otherwise {@code SCHEDULE_MANAGE_ALL} covers the institution and
     * {@code SCHEDULE_MANAGE_ASSIGNED} covers explicitly assigned providers only.
     */
    public boolean canAccessProvider(InstitutionMembership membership, AppUser actor, Provider provider) {
        if (membership == null || !membership.isActive() || provider == null || isMainAdmin(actor)) {
            return false;
        }
        if (provider.getUser() != null && actor != null
                && Objects.equals(provider.getUser().getId(), actor.getId())) {
            return true;
        }
        if (actor != null && actor.getAccountType() == AccountType.INSTITUTIONAL_PROVIDER) {
            return false;
        }
        Set<InstitutionPermission> granted = permissions(membership);
        if (granted.contains(InstitutionPermission.SCHEDULE_MANAGE_ALL)) {
            return true;
        }
        return granted.contains(InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)
                && staffProviderRepository.existsByMembership_IdAndProvider_Id(
                        membership.getId(), provider.getId());
    }

    public boolean hasProviderPermission(Long institutionId, Provider provider, AppUser actor,
                                         InstitutionPermission permission) {
        if (isMainAdmin(actor) || actor == null || !actor.isActive() || !actor.isVerified()
                || provider == null || provider.getInstitution() == null
                || !Objects.equals(provider.getInstitution().getId(), institutionId)) {
            return false;
        }
        Institution institution = provider.getInstitution();
        if (!institution.getStatus().isOperational()) {
            return false;
        }
        InstitutionMembership membership = findMembership(institutionId, actor.getId());
        if (membership == null || !membership.isActive()
                || membership.getRole() == null || !membership.getRole().isActive()) {
            return false;
        }
        return permissions(membership).contains(permission)
                && canAccessProvider(membership, actor, provider);
    }

    public void requireProviderPermission(Long institutionId, Long providerId, String username,
                                          InstitutionPermission permission) {
        AppUser actor = requireUser(username);
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (provider.getInstitution() == null
                || !Objects.equals(provider.getInstitution().getId(), institutionId)) {
            throw new ForbiddenException("Provider does not belong to this institution");
        }
        if (!hasProviderPermission(institutionId, provider, actor, permission)) {
            throw new ForbiddenException("Permission is required: " + permission.name());
        }
    }
}
