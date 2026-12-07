package com.example.conversationHub.domain.enums;

/**
 * Permissions that an institution may grant to one of its own roles.
 *
 * <p>This catalogue is intentionally code-defined. A role editor can only choose from these
 * values, so an institution can never grant itself platform-level authority such as
 * {@code MAIN_ADMIN}. The strings are persisted in {@code institution_role_permission}.</p>
 */
public enum InstitutionPermission {

    INSTITUTION_PROFILE_MANAGE(
            "Institution profile",
            "Edit the institution's contact and profile details",
            PermissionScope.INSTITUTION),

    ROLE_MANAGE(
            "Role management",
            "Create, edit and delete institution roles and their permissions",
            PermissionScope.INSTITUTION),

    STAFF_MANAGE(
            "Staff management",
            "Add or remove staff, assign roles and set provider scope",
            PermissionScope.INSTITUTION),

    PROVIDER_MANAGE(
            "Provider management",
            "Create and edit providers that belong to the institution",
            PermissionScope.INSTITUTION),

    PROVIDER_VERIFY(
            "Provider verification",
            "Verify or reject institutional providers",
            PermissionScope.INSTITUTION),

    SCHEDULE_MANAGE_ALL(
            "Schedules: all providers",
            "Manage availability for every provider in the institution",
            PermissionScope.INSTITUTION),

    SCHEDULE_MANAGE_ASSIGNED(
            "Schedules: assigned providers",
            "Manage availability for assigned providers and the staff member's own provider profile",
            PermissionScope.ASSIGNED),

    BOOKING_VIEW(
            "Appointments: view",
            "View appointments, limited by the role's provider scope",
            PermissionScope.ASSIGNED),

    BOOKING_DECIDE(
            "Appointments: decisions",
            "Approve, reject or complete appointments, limited by the role's provider scope",
            PermissionScope.ASSIGNED),

    BOOKING_CANCEL(
            "Appointments: cancel",
            "Cancel or reschedule appointments, limited by the role's provider scope",
            PermissionScope.ASSIGNED),

    REPORT_VIEW(
            "Reports: view",
            "View institution-level reports",
            PermissionScope.INSTITUTION),

    REPORT_EXPORT(
            "Reports: export",
            "Export institution reports as CSV",
            PermissionScope.INSTITUTION),

    AUDIT_VIEW(
            "Audit: view",
            "View audit entries for the institution",
            PermissionScope.INSTITUTION);

    public enum PermissionScope {
        INSTITUTION,
        ASSIGNED
    }

    private final String label;
    private final String description;
    private final PermissionScope scope;

    InstitutionPermission(String label, String description, PermissionScope scope) {
        this.label = label;
        this.description = description;
        this.scope = scope;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    public PermissionScope getScope() {
        return scope;
    }
}
