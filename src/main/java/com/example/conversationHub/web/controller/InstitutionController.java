package com.example.conversationHub.web.controller;

import com.example.conversationHub.service.InstitutionRoleService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.InstitutionServiceCatalogService;
import com.example.conversationHub.service.InstitutionAuditService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.StaffService;
import com.example.conversationHub.web.dto.ApiResponse;
import com.example.conversationHub.web.dto.DecisionReasonRequest;
import com.example.conversationHub.web.dto.AssignProvidersRequest;
import com.example.conversationHub.web.dto.ServiceActivationRequest;
import com.example.conversationHub.web.dto.ServiceRequest;
import com.example.conversationHub.web.dto.AssignRoleRequest;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.CreateStaffRequest;
import com.example.conversationHub.web.dto.StaffRegistrationResult;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.InstitutionRoleRequest;
import com.example.conversationHub.web.dto.InstitutionRoleActivationRequest;
import com.example.conversationHub.web.dto.ProviderUpdateRequest;
import com.example.conversationHub.web.dto.RolePermissionsRequest;
import com.example.conversationHub.web.dto.TransferPrimaryManagerRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/institutions")
public class InstitutionController {

    private final StaffService staffService;
    private final ProviderManagementService providerManagementService;
    private final InstitutionService institutionService;
    private final InstitutionRoleService roleService;
    private final InstitutionAuditService auditService;
    private final InstitutionServiceCatalogService serviceCatalogService;

    public InstitutionController(StaffService staffService,
                                 ProviderManagementService providerManagementService,
                                 InstitutionService institutionService,
                                 InstitutionRoleService roleService,
                                 InstitutionAuditService auditService,
                                 InstitutionServiceCatalogService serviceCatalogService) {
        this.staffService = staffService;
        this.providerManagementService = providerManagementService;
        this.institutionService = institutionService;
        this.roleService = roleService;
        this.auditService = auditService;
        this.serviceCatalogService = serviceCatalogService;
    }

    @GetMapping("/{institutionId}/services")
    public ApiResponse services(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Institution services retrieved",
                serviceCatalogService.list(institutionId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/services/assignable")
    public ApiResponse assignableServices(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Assignable institution services retrieved",
                serviceCatalogService.listAssignable(institutionId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/services/categories")
    public ApiResponse serviceCategories(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Institution service categories retrieved",
                serviceCatalogService.categories(institutionId, authentication.getName()));
    }

    @PostMapping("/{institutionId}/services")
    public ResponseEntity<ApiResponse> createService(@PathVariable Long institutionId,
                                                      Authentication authentication,
                                                      @Valid @RequestBody ServiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Institution service created",
                serviceCatalogService.create(institutionId, authentication.getName(), request)));
    }

    @PutMapping("/{institutionId}/services/{serviceId}")
    public ApiResponse updateService(@PathVariable Long institutionId,
                                     @PathVariable Long serviceId,
                                     Authentication authentication,
                                     @Valid @RequestBody ServiceRequest request) {
        return ApiResponse.ok("Institution service updated", serviceCatalogService.update(
                institutionId, serviceId, authentication.getName(), request));
    }

    @PatchMapping("/{institutionId}/services/{serviceId}/active")
    public ApiResponse setServiceActive(@PathVariable Long institutionId,
                                        @PathVariable Long serviceId,
                                        Authentication authentication,
                                        @Valid @RequestBody ServiceActivationRequest request) {
        return ApiResponse.ok(request.active() ? "Institution service activated" : "Institution service deactivated",
                serviceCatalogService.setActive(institutionId, serviceId, authentication.getName(), request.active()));
    }

    @PutMapping("/{institutionId}")
    public ApiResponse updateInstitution(@PathVariable Long institutionId,
                                         Authentication authentication,
                                         @Valid @RequestBody InstitutionRequest request) {
        institutionService.updateInstitution(institutionId, authentication.getName(), request);
        return ApiResponse.ok("Institution updated", null);
    }

    @PutMapping("/{institutionId}/primary-manager")
    public ApiResponse transferPrimaryManager(@PathVariable Long institutionId,
                                              Authentication authentication,
                                              @Valid @RequestBody TransferPrimaryManagerRequest request) {
        institutionService.transferPrimaryManager(
                institutionId, request.targetUserId(), authentication.getName());
        return ApiResponse.ok("Primary Institution Manager transferred", null);
    }

    @PostMapping("/{institutionId}/staff")
    public ResponseEntity<ApiResponse> createStaff(@PathVariable Long institutionId,
                                                   Authentication authentication,
                                                   @Valid @RequestBody CreateStaffRequest request) {
        StaffRegistrationResult registration = staffService.createStaffWithTemporaryCredential(
                institutionId, authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok("Staff account created", registration));
    }

    @GetMapping("/{institutionId}/staff")
    public ApiResponse staff(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Institution staff retrieved",
                staffService.listStaff(institutionId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/staff/pending")
    public ApiResponse pendingStaff(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Pending staff retrieved",
                staffService.listPendingStaff(institutionId, authentication.getName()));
    }

    @PostMapping("/{institutionId}/staff/{userId}/verify")
    public ApiResponse verifyStaff(@PathVariable Long institutionId,
                                   @PathVariable Long userId,
                                   Authentication authentication) {
        staffService.verify(institutionId, userId, authentication.getName());
        return ApiResponse.ok("Staff verified", null);
    }

    @PostMapping("/{institutionId}/staff/{userId}/reject")
    public ApiResponse rejectStaff(@PathVariable Long institutionId,
                                   @PathVariable Long userId,
                                   Authentication authentication) {
        staffService.reject(institutionId, userId, authentication.getName());
        return ApiResponse.ok("Staff verification rejected", null);
    }

    @PostMapping("/{institutionId}/staff/{userId}/remove")
    public ApiResponse removeStaff(@PathVariable Long institutionId,
                                   @PathVariable Long userId,
                                   Authentication authentication) {
        staffService.removeStaff(institutionId, userId, authentication.getName());
        return ApiResponse.ok("Staff removed", null);
    }

    @DeleteMapping("/{institutionId}/staff/{userId}")
    public ApiResponse deleteStaff(@PathVariable Long institutionId,
                                   @PathVariable Long userId,
                                   Authentication authentication) {
        staffService.removeStaff(institutionId, userId, authentication.getName());
        return ApiResponse.ok("Staff removed", null);
    }

    @PostMapping("/{institutionId}/providers")
    public ResponseEntity<ApiResponse> createProvider(@PathVariable Long institutionId,
                                                      Authentication authentication,
                                                      @Valid @RequestBody CreateInstitutionalProviderRequest request) {
        Long id = providerManagementService.createInstitutionalProvider(
                institutionId, authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Institutional provider created", id));
    }

    @GetMapping("/{institutionId}/providers")
    public ApiResponse providers(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Institution providers retrieved",
                providerManagementService.listInstitutionProviders(institutionId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/providers/{providerId}/edit-details")
    public ApiResponse providerEditDetails(@PathVariable Long institutionId,
                                           @PathVariable Long providerId,
                                           Authentication authentication) {
        return ApiResponse.ok("Institutional provider details retrieved",
                providerManagementService.getInstitutionalProviderForEdit(
                        institutionId, providerId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/audit-logs")
    public ApiResponse auditLogs(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Institution audit log retrieved",
                auditService.list(institutionId, authentication.getName()));
    }

    @PutMapping("/{institutionId}/providers/{providerId}")
    public ApiResponse updateProvider(@PathVariable Long institutionId,
                                      @PathVariable Long providerId,
                                      Authentication authentication,
                                      @Valid @RequestBody ProviderUpdateRequest request) {
        providerManagementService.updateInstitutionalProvider(
                institutionId, providerId, authentication.getName(), request);
        return ApiResponse.ok("Institutional provider updated", null);
    }

    // ---------------------------------------------------------------------
    // Institution-defined roles and permissions (FR-2.5)
    // ---------------------------------------------------------------------

    @GetMapping("/{institutionId}/roles")
    public ApiResponse roles(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Institution roles retrieved",
                roleService.listRoles(institutionId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/roles/assignable")
    public ApiResponse assignableRoles(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Assignable institution roles retrieved",
                roleService.listAssignableRoles(institutionId, authentication.getName()));
    }

    @GetMapping("/{institutionId}/permissions")
    public ApiResponse permissions(@PathVariable Long institutionId, Authentication authentication) {
        return ApiResponse.ok("Permission catalogue retrieved",
                roleService.permissionCatalog(institutionId, authentication.getName()));
    }

    @PostMapping("/{institutionId}/roles")
    public ResponseEntity<ApiResponse> createRole(@PathVariable Long institutionId,
                                                  Authentication authentication,
                                                  @Valid @RequestBody InstitutionRoleRequest request) {
        Long id = roleService.createRole(institutionId, authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Institution role created", id));
    }

    @PutMapping("/{institutionId}/roles/{roleId}")
    public ApiResponse updateRole(@PathVariable Long institutionId,
                                  @PathVariable Long roleId,
                                  Authentication authentication,
                                  @Valid @RequestBody InstitutionRoleRequest request) {
        roleService.updateRole(institutionId, roleId, authentication.getName(), request);
        return ApiResponse.ok("Institution role updated", null);
    }

    @PutMapping("/{institutionId}/roles/{roleId}/permissions")
    public ApiResponse updateRolePermissions(@PathVariable Long institutionId,
                                             @PathVariable Long roleId,
                                             Authentication authentication,
                                             @Valid @RequestBody RolePermissionsRequest request) {
        roleService.updateRolePermissions(institutionId, roleId, authentication.getName(),
                request.permissions());
        return ApiResponse.ok("Institution role permissions updated", null);
    }

    @DeleteMapping("/{institutionId}/roles/{roleId}")
    public ApiResponse deleteRole(@PathVariable Long institutionId,
                                  @PathVariable Long roleId,
                                  Authentication authentication) {
        roleService.deleteRole(institutionId, roleId, authentication.getName());
        return ApiResponse.ok("Institution role deleted", null);
    }

    @PatchMapping("/{institutionId}/roles/{roleId}/active")
    public ApiResponse setRoleActive(@PathVariable Long institutionId,
                                     @PathVariable Long roleId,
                                     Authentication authentication,
                                     @Valid @RequestBody InstitutionRoleActivationRequest request) {
        roleService.setRoleActive(
                institutionId, roleId, authentication.getName(), request.active());
        return ApiResponse.ok(request.active() ? "Institution role activated"
                : "Institution role deactivated", null);
    }

    @PutMapping("/{institutionId}/staff/{userId}/role")
    public ApiResponse changeStaffRole(@PathVariable Long institutionId,
                                       @PathVariable Long userId,
                                       Authentication authentication,
                                       @Valid @RequestBody AssignRoleRequest request) {
        staffService.changeRole(institutionId, userId, request.roleId(), authentication.getName());
        return ApiResponse.ok("Staff role updated", null);
    }

    @PutMapping("/{institutionId}/staff/{userId}/providers")
    public ApiResponse setStaffProviders(@PathVariable Long institutionId,
                                         @PathVariable Long userId,
                                         Authentication authentication,
                                         @Valid @RequestBody AssignProvidersRequest request) {
        staffService.setAssignedProviders(institutionId, userId, request.providerIds(),
                authentication.getName());
        return ApiResponse.ok("Staff provider scope updated", null);
    }
}
