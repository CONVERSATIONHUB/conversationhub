package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRoleRepository;
import com.example.conversationHub.web.dto.InstitutionRoleRequest;
import com.example.conversationHub.web.dto.InstitutionRoleView;
import com.example.conversationHub.web.dto.PermissionView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional
public class InstitutionRoleService {

    private static final Set<InstitutionPermission> MANAGER_PERMISSIONS =
            EnumSet.allOf(InstitutionPermission.class);

    private static final Set<InstitutionPermission> OPERATIONAL_PERMISSIONS =
            EnumSet.of(InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED,
                    InstitutionPermission.BOOKING_VIEW,
                    InstitutionPermission.BOOKING_DECIDE,
                    InstitutionPermission.BOOKING_CANCEL);

    private final InstitutionRoleRepository roleRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final InstitutionAccessService accessService;
    private final AuditService auditService;

    public InstitutionRoleService(InstitutionRoleRepository roleRepository,
                                  InstitutionMembershipRepository membershipRepository,
                                  InstitutionAccessService accessService,
                                  AuditService auditService) {
        this.roleRepository = roleRepository;
        this.membershipRepository = membershipRepository;
        this.accessService = accessService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<InstitutionRoleView> listRoles(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        return roleRepository.findByInstitution_IdOrderByNameAsc(institutionId).stream()
                .map(InstitutionRoleService::toView)
                .toList();
    }

    /**
     * Active roles the caller may assign to staff members under {@code STAFF_MANAGE}, obeying
     * the same anti-escalation rules as {@link #resolveAssignableRole(Long, Long, AppUser)}.
     */
    @Transactional(readOnly = true)
    public List<InstitutionRoleView> listAssignableRoles(Long institutionId, String username) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        boolean owner = accessService.isOwnerManager(institutionId, actor);
        Set<InstitutionPermission> own = owner ? Set.of() : accessService.permissionsOf(institutionId, actor);
        return roleRepository.findByInstitution_IdOrderByNameAsc(institutionId).stream()
                .filter(InstitutionRole::isActive)
                .filter(role -> owner
                        || (!role.isProtectedRole() && own.containsAll(role.getPermissions())))
                .map(InstitutionRoleService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PermissionView> permissionCatalog(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        return Arrays.stream(InstitutionPermission.values())
                .map(permission -> new PermissionView(permission, permission.getLabel(),
                        permission.getDescription(), permission.getScope()))
                .toList();
    }

    public Long createRole(Long institutionId, String username, InstitutionRoleRequest request) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        Institution institution = accessService.requireInstitution(institutionId);

        Set<InstitutionPermission> requested = clean(request.permissions());
        ensureCanGrant(institutionId, actor, requested);
        ensureNameAvailable(institutionId, request.name(), null);

        InstitutionRole role = new InstitutionRole();
        role.setInstitution(institution);
        role.setName(request.name().trim());
        role.setDescription(request.description());
        role.setSystemKey(null);
        role.setProtectedRole(false);
        role.setActive(true);
        role.setCreatedBy(actor);
        role.setPermissions(new LinkedHashSet<>(requested));
        InstitutionRole saved = roleRepository.save(role);
        auditService.recordInstitution(actor, institution, "ROLE_CREATED",
                "INSTITUTION_ROLE", saved.getId(),
                Map.of("name", saved.getName(), "permissions", requested));
        return saved.getId();
    }

    public void updateRole(Long institutionId, Long roleId, String username,
                           InstitutionRoleRequest request) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        InstitutionRole role = requireRole(institutionId, roleId);

        if (role.isProtectedRole()
                && !Objects.equals(role.getName(), request.name() == null ? null : request.name().trim())) {
            throw new IllegalStateException("A protected role cannot be renamed");
        }
        ensureCanEdit(role, actor, institutionId);
        ensureNameAvailable(institutionId, request.name(), roleId);

        String oldName = role.getName();
        role.setName(request.name().trim());
        role.setDescription(request.description());
        roleRepository.save(role);
        auditService.recordInstitution(actor, role.getInstitution(), "ROLE_UPDATED",
                "INSTITUTION_ROLE", role.getId(),
                Map.of("oldName", oldName, "newName", role.getName()));
    }

    public void updateRolePermissions(Long institutionId, Long roleId, String username,
                                      Set<InstitutionPermission> permissions) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        InstitutionRole role = requireRole(institutionId, roleId);
        if (role.isProtectedRole() && InstitutionRole.SYSTEM_MANAGER.equals(role.getSystemKey())) {
            throw new IllegalStateException("The manager role always keeps the full permission set");
        }
        ensureCanEdit(role, actor, institutionId);
        Set<InstitutionPermission> requested = clean(permissions);
        ensureCanGrant(institutionId, actor, requested);

        Set<InstitutionPermission> previous = new LinkedHashSet<>(role.getPermissions());
        role.setPermissions(new LinkedHashSet<>(requested));
        roleRepository.save(role);
        auditService.recordInstitution(actor, role.getInstitution(), "ROLE_PERMISSIONS_CHANGED",
                "INSTITUTION_ROLE", role.getId(),
                Map.of("previousPermissions", previous, "permissions", requested));
    }

    public void deleteRole(Long institutionId, Long roleId, String username) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        InstitutionRole role = requireRole(institutionId, roleId);
        if (role.isProtectedRole()) {
            throw new IllegalStateException("A protected role cannot be deleted");
        }
        if (membershipRepository.countByRole_Id(roleId) > 0) {
            throw new IllegalStateException("Reassign the role's members before deleting it");
        }
        roleRepository.delete(role);
        auditService.recordInstitution(actor, role.getInstitution(), "ROLE_DELETED",
                "INSTITUTION_ROLE", roleId, Map.of("name", role.getName()));
    }

    public void setRoleActive(Long institutionId, Long roleId, String username, boolean active) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.ROLE_MANAGE);
        InstitutionRole role = requireRole(institutionId, roleId);
        if (role.isProtectedRole() && !active) {
            throw new IllegalStateException("A protected role cannot be deactivated");
        }
        ensureCanEdit(role, actor, institutionId);
        if (role.isActive() == active) {
            return;
        }
        role.setActive(active);
        roleRepository.save(role);
        auditService.recordInstitution(actor, role.getInstitution(),
                active ? "ROLE_ACTIVATED" : "ROLE_DEACTIVATED",
                "INSTITUTION_ROLE", role.getId(), Map.of("name", role.getName()));
    }

    /**
     * Idempotently creates the protected manager role and the default operational roles for an
     * institution. Safe to call at registration, approval and startup migration.
     */
    public void ensureDefaultRoles(Institution institution, AppUser createdBy) {
        ensureRole(institution, createdBy, InstitutionRole.SYSTEM_MANAGER, "Institution Manager",
                "Full control of this institution, including roles and staff.", MANAGER_PERMISSIONS, true);
        ensureRole(institution, createdBy, InstitutionRole.SYSTEM_OFFICER, "Officer",
                "Schedules and appointments for assigned providers.", OPERATIONAL_PERMISSIONS, false);
        ensureRole(institution, createdBy, InstitutionRole.SYSTEM_PROVIDER, "Provider",
                "Own schedule and appointment decisions.", OPERATIONAL_PERMISSIONS, false);
    }

    @Transactional(readOnly = true)
    public InstitutionRole defaultRole(Long institutionId, String systemKey) {
        return roleRepository.findByInstitution_IdAndSystemKey(institutionId, systemKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Default role is missing for this institution: " + systemKey));
    }

    /**
     * Resolves the role selected by a manager, applying the anti-escalation rule: a delegated
     * role manager cannot assign a role whose permissions exceed their own.
     */
    public InstitutionRole resolveAssignableRole(Long institutionId, Long roleId, AppUser actor) {
        InstitutionRole role = roleId == null
                ? defaultRole(institutionId, InstitutionRole.SYSTEM_OFFICER)
                : requireRole(institutionId, roleId);
        if (!role.isActive()) {
            throw new IllegalArgumentException("Role is not active");
        }
        boolean owner = accessService.isOwnerManager(institutionId, actor);
        if (!owner) {
            if (role.isProtectedRole()) {
                throw new ForbiddenException("Only the institution manager can assign this role");
            }
            Set<InstitutionPermission> own = accessService.permissionsOf(institutionId, actor);
            if (!own.containsAll(role.getPermissions())) {
                throw new ForbiddenException(
                        "You cannot assign a role with permissions you do not hold");
            }
        }
        return role;
    }

    public InstitutionRole requireRole(Long institutionId, Long roleId) {
        return roleRepository.findByIdAndInstitution_Id(roleId, institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Role does not belong to this institution"));
    }

    private void ensureRole(Institution institution, AppUser createdBy, String systemKey,
                            String name, String description,
                            Set<InstitutionPermission> permissions, boolean protectedRole) {
        if (roleRepository.findByInstitution_IdAndSystemKey(institution.getId(), systemKey).isPresent()) {
            return;
        }
        // Avoid a name clash if a manager already created a role with the default name.
        String resolvedName = name;
        int suffix = 2;
        while (roleRepository.existsByInstitution_IdAndNameIgnoreCase(institution.getId(), resolvedName)) {
            resolvedName = name + " " + suffix++;
        }
        InstitutionRole role = new InstitutionRole();
        role.setInstitution(institution);
        role.setName(resolvedName);
        role.setDescription(description);
        role.setSystemKey(systemKey);
        role.setProtectedRole(protectedRole);
        role.setActive(true);
        role.setCreatedBy(createdBy);
        role.setPermissions(new LinkedHashSet<>(permissions));
        roleRepository.save(role);
    }

    private void ensureCanEdit(InstitutionRole role, AppUser actor, Long institutionId) {
        boolean owner = accessService.isOwnerManager(institutionId, actor);
        if (role.isProtectedRole() && !owner) {
            throw new ForbiddenException("Only the institution manager can edit this role");
        }
        if (!owner) {
            Set<InstitutionPermission> own = accessService.permissionsOf(institutionId, actor);
            if (!own.containsAll(role.getPermissions())) {
                throw new ForbiddenException("You cannot edit a role with permissions you do not hold");
            }
        }
    }

    private void ensureCanGrant(Long institutionId, AppUser actor,
                                Set<InstitutionPermission> requested) {
        if (accessService.isOwnerManager(institutionId, actor)) {
            return;
        }
        Set<InstitutionPermission> own = accessService.permissionsOf(institutionId, actor);
        if (!own.containsAll(requested)) {
            throw new ForbiddenException("You cannot grant permissions you do not hold");
        }
    }

    private void ensureNameAvailable(Long institutionId, String name, Long exceptRoleId) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Role name is required");
        }
        boolean exists = exceptRoleId == null
                ? roleRepository.existsByInstitution_IdAndNameIgnoreCase(institutionId, name.trim())
                : roleRepository.existsByInstitution_IdAndNameIgnoreCaseAndIdNot(
                        institutionId, name.trim(), exceptRoleId);
        if (exists) {
            throw new IllegalStateException("A role with this name already exists in the institution");
        }
    }

    private Set<InstitutionPermission> clean(Set<InstitutionPermission> permissions) {
        Set<InstitutionPermission> cleaned = new LinkedHashSet<>();
        if (permissions != null) {
            permissions.stream().filter(Objects::nonNull).forEach(cleaned::add);
        }
        return cleaned;
    }

    public static InstitutionRoleView toView(InstitutionRole role) {
        return new InstitutionRoleView(
                role.getId(),
                role.getInstitution() == null ? null : role.getInstitution().getId(),
                role.getName(),
                role.getDescription(),
                role.getSystemKey(),
                role.isProtectedRole(),
                role.isActive(),
                role.getPermissions() == null ? Set.of() : Set.copyOf(role.getPermissions())
        );
    }
}
