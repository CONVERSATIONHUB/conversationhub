package com.example.conversationHub.web.controller;

import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.service.AdminQueryService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.VerificationDocumentStorageService;
import com.example.conversationHub.web.dto.ApiResponse;
import com.example.conversationHub.web.dto.DecisionReasonRequest;
import com.example.conversationHub.web.dto.InstitutionStatusRequest;
import com.example.conversationHub.web.dto.ProviderLifecycleRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.AdminIndependentProviderRegistrationRequest;
import com.example.conversationHub.web.dto.ProviderRegistrationResult;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
    private final VerificationDocumentStorageService documentStorageService;

    public AdminController(InstitutionService institutionService,
                           ProviderManagementService providerManagementService,
                           AdminQueryService adminQueryService,
                           VerificationDocumentStorageService documentStorageService) {
        this.institutionService = institutionService;
        this.providerManagementService = providerManagementService;
        this.adminQueryService = adminQueryService;
        this.documentStorageService = documentStorageService;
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

    @GetMapping("/providers/pending")
    public ApiResponse pendingProviders(Authentication authentication) {
        var stats = providerManagementService.independentProviderAggregates(authentication.getName());
        return ApiResponse.ok("Aggregate independent-provider statistics retrieved",
                stats.byVerificationStatus().getOrDefault("PENDING", 0L));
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
                .body(ApiResponse.ok("Independent provider registration created", result));
    }

    @GetMapping("/providers/{id}/verification")
    public ApiResponse providerVerification1(@PathVariable Long id, Authentication authentication) {
        return ApiResponse.ok("Provider verification details retrieved",
                providerManagementService.verificationDetail(id, authentication.getName()));
    }

    @GetMapping("/providers/{id}/documents")
    public ApiResponse providerDocuments(@PathVariable Long id, Authentication authentication) {
        return ApiResponse.ok("Provider verification documents retrieved",
                documentStorageService.listDocumentsForAdminReview(id, authentication.getName()));
    }

    @GetMapping("/providers/{id}/documents/{documentId}")
    public ResponseEntity<Resource> downloadProviderDocument(@PathVariable Long id,
                                                             @PathVariable Long documentId,
                                                             Authentication authentication) {
        var loaded = documentStorageService.loadDocumentForAdminReview(
                id, documentId, authentication.getName());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.metadata().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + loaded.metadata().getOriginalFilename() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(loaded.resource());
    }

    @GetMapping("/providers/{id}/decisions")
    public ApiResponse providerDecisions(@PathVariable Long id, Authentication authentication) {
        return ApiResponse.ok("Provider decision history retrieved",
                providerManagementService.providerDecisionHistory(id, authentication.getName()));
    }

    @PutMapping("/providers/{id}/lifecycle")
    public ApiResponse changeProviderLifecycle(@PathVariable Long id,
                                               @Valid @RequestBody ProviderLifecycleRequest request,
                                               Authentication authentication) {
        providerManagementService.changeIndependentProviderLifecycle(id, request.status(),
                request.reason(), authentication.getName());
        return ApiResponse.ok("Provider status updated", null);
    }

    @PostMapping("/providers/{id}/verify")
    public ApiResponse verifyProvider(@PathVariable Long id,
                                      @Valid @RequestBody(required = false) DecisionReasonRequest request,
                                      Authentication authentication) {
        providerManagementService.verifyIndependentProvider(id, authentication.getName(),
                request == null ? null : request.reason());
        return ApiResponse.ok("Independent provider verified", null);
    }

    @PostMapping("/providers/{id}/reject")
    public ApiResponse rejectProvider(@PathVariable Long id,
                                      @Valid @RequestBody DecisionReasonRequest request,
                                      Authentication authentication) {
        providerManagementService.rejectIndependentProvider(id, authentication.getName(), request.reason());
        return ApiResponse.ok("Independent provider rejected", null);
    }

    @GetMapping("/audit-logs")
    public ApiResponse auditLogs(Authentication authentication) {
        return ApiResponse.ok("Audit logs retrieved",
                adminQueryService.recentAuditLogs(authentication.getName()));
    }
}
