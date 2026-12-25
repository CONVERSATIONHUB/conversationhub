package com.example.conversationHub.web.dto;

import java.util.List;
import java.util.Set;

/**
 * Frontend visibility policy derived from the backend account role, institution role
 * permissions and provider ownership. Templates gate sections, navigation links and actions
 * on this view so that a user only sees what the backend actually permits.
 */
public record RoleVisibilityView(
        String accountType,
        String institutionRoleLabel,
        List<String> permissionLabels,
        Set<String> permissions,
        boolean seeker,
        boolean mainAdmin,
        boolean ownProvider,
        boolean institutionStaff,
        boolean bookings,
        boolean bookingDecide,
        boolean institutionProviders,
        boolean institutionManage,
        boolean reports,
        boolean audit,
        boolean pendingApprovals,
        boolean adminManage,
        boolean account
) {

    public static RoleVisibilityView none() {
        return new RoleVisibilityView(null, null, List.of(), Set.of(),
                false, false, false, false, false, false, false, false, false,
                false, false, false, false);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
