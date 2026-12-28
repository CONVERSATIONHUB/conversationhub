package com.example.conversationHub.web.controller;

import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.service.AdminQueryService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.web.dto.ApiResponse;
import com.example.conversationHub.web.dto.InstitutionStatusRequest;
import com.example.conversationHub.web.dto.ProviderLifecycleRequest;
import com.example.conversationHub.web.dto.AdminIndependentProviderRegistrationRequest;
import com.example.conversationHub.web.dto.ProviderRegistrationResult;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final InstitutionService institutionService;
    private final ProviderManagementService providerManagementService;
    private final AdminQueryService adminQueryService;
    private final MessageSource messageSource;

    public AdminController(InstitutionService institutionService,
                           ProviderManagementService providerManagementService,
                           AdminQueryService adminQueryService,
                           MessageSource messageSource) {
        this.institutionService = institutionService;
        this.providerManagementService = providerManagementService;
        this.adminQueryService = adminQueryService;
        this.messageSource = messageSource;
    }

    @GetMapping("/institutions")
    public ApiResponse institutions(@RequestParam(required = false) InstitutionStatus status,
                                    Authentication authentication) {
        if (status == null) {
            return ApiResponse.ok("Institutions retrieved",
                    institutionService.listOperationalForAdmin(authentication.getName()));
        }
        return ApiResponse.ok("Institutions retrieved",
                institutionService.listByStatus(status, authentication.getName()));
    }

    @GetMapping("/institutions/{id}/history")
    public ApiResponse institutionHistory(@PathVariable Long id, Authentication authentication) {
        return ApiResponse.ok("Institution decision history retrieved",
                institutionService.decisionHistory(id, authentication.getName()));
    }

    @PutMapping("/institutions/{id}/status")
    public ApiResponse changeInstitutionStatus(@PathVariable Long id,
                                               @Valid @RequestBody InstitutionStatusRequest request,
                                               Authentication authentication) {
        institutionService.changeStatus(id, request.status(), authentication.getName(), request.reason());
        return ApiResponse.ok("Institution status updated", null);
    }

    @GetMapping("/providers")
    public ApiResponse providers(Authentication authentication) {
        return ApiResponse.ok("Aggregate independent-provider statistics retrieved",
                providerManagementService.independentProviderAggregates(authentication.getName()));
    }

    @PostMapping("/providers")
    public ResponseEntity<ApiResponse> registerProvider(
            @Valid @RequestBody AdminIndependentProviderRegistrationRequest request,
            Authentication authentication) {
        ProviderRegistrationResult result = providerManagementService.registerIndependentProviderByAdmin(
                request, authentication.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(messageSource.getMessage(
                        "admin.registration.provider.apiSuccess", null, LocaleContextHolder.getLocale()), result));
    }

    @PutMapping("/providers/{id}/lifecycle")
    public ApiResponse changeProviderLifecycle(@PathVariable Long id,
                                               @Valid @RequestBody ProviderLifecycleRequest request,
                                               Authentication authentication) {
        providerManagementService.changeIndependentProviderLifecycle(id, request.status(),
                request.reason(), authentication.getName());
        return ApiResponse.ok("Provider status updated", null);
    }

    @GetMapping("/audit-logs")
    public ApiResponse auditLogs(Authentication authentication) {
        return ApiResponse.ok("Audit logs retrieved",
                adminQueryService.recentAuditLogs(authentication.getName()));
    }
}
