package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.web.dto.RoleVisibilityView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Computes the frontend visibility policy directly from the backend role model:
 * account type, effective institution role permissions and provider ownership.
 */
@Service
@Transactional(readOnly = true)
public class WebRoleVisibilityService {

    private static final Set<InstitutionPermission> INSTITUTION_ADMIN_PERMISSIONS = EnumSet.of(
            InstitutionPermission.INSTITUTION_PROFILE_MANAGE,
            InstitutionPermission.ROLE_MANAGE,
            InstitutionPermission.STAFF_MANAGE,
            InstitutionPermission.PROVIDER_MANAGE,
            InstitutionPermission.PROVIDER_VERIFY,
            InstitutionPermission.REPORT_VIEW,
            InstitutionPermission.AUDIT_VIEW);

    private final CurrentUserService currentUserService;
    private final InstitutionAccessService accessService;

    public WebRoleVisibilityService(CurrentUserService currentUserService,
                                    InstitutionAccessService accessService) {
        this.currentUserService = currentUserService;
        this.accessService = accessService;
    }

    public RoleVisibilityView forUsername(String username) {
        if (username == null || username.isBlank()) {
            return RoleVisibilityView.none();
        }
        AppUser user;
        try {
            user = currentUserService.require(username);
        } catch (IllegalArgumentException missing) {
            return RoleVisibilityView.none();
        }
        AccountType accountType = user.getAccountType();
        if (accountType == null || accountType == AccountType.GUEST) {
            return RoleVisibilityView.none();
        }

        boolean mainAdmin = accessService.isMainAdmin(user);
        boolean seeker = accountType == AccountType.SEEKER;
        boolean ownProvider = user.getProvider() != null;
        List<InstitutionMembership> memberships = mainAdmin
                ? List.of()
                : accessService.usableMemberships(user);

        Set<InstitutionPermission> effective = memberships.stream()
                .flatMap(membership -> accessService.permissions(membership).stream())
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(InstitutionPermission.class)));
        Set<String> permissionNames = effective.stream()
                .map(Enum::name)
                .collect(Collectors.toSet());
        List<String> permissionLabels = Arrays.stream(InstitutionPermission.values())
                .filter(effective::contains)
                .map(InstitutionPermission::getLabel)
                .toList();
        String institutionRoleLabel = memberships.stream()
                .map(membership -> membership.getRole().getName())
                .distinct()
                .sorted()
                .collect(Collectors.joining(", "));

        boolean canListInstitutionProviders = accountType != AccountType.INSTITUTIONAL_PROVIDER && memberships.stream()
                .anyMatch(membership -> accessService.permissions(membership).stream()
                        .anyMatch(InstitutionAccessService.PROVIDER_LIST_PERMISSIONS::contains));

        boolean bookings = seeker || (ownProvider && accountType == AccountType.INDEPENDENT_PROVIDER)
                || effective.contains(InstitutionPermission.BOOKING_VIEW)
                || (accountType == AccountType.INSTITUTIONAL_PROVIDER
                && (effective.contains(InstitutionPermission.BOOKING_DECIDE)
                || effective.contains(InstitutionPermission.BOOKING_CANCEL)));
        boolean bookingDecide = !seeker && !mainAdmin
                && (effective.contains(InstitutionPermission.BOOKING_DECIDE)
                || (ownProvider && accountType == AccountType.INDEPENDENT_PROVIDER));
        boolean institutionManage = effective.stream().anyMatch(INSTITUTION_ADMIN_PERMISSIONS::contains);

        return new RoleVisibilityView(
                accountType.name(),
                institutionRoleLabel.isEmpty() ? null : institutionRoleLabel,
                permissionLabels,
                permissionNames,
                seeker,
                mainAdmin,
                ownProvider,
                !memberships.isEmpty(),
                bookings,
                bookingDecide,
                canListInstitutionProviders,
                institutionManage,
                effective.contains(InstitutionPermission.REPORT_VIEW),
                mainAdmin,
                mainAdmin,
                mainAdmin,
                true
        );
    }
}
