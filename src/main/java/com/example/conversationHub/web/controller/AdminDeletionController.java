package com.example.conversationHub.web.controller;

import com.example.conversationHub.service.AdminEntityDeletionService;
import com.example.conversationHub.web.dto.AdminEntityDeletionRequest;
import com.example.conversationHub.web.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminDeletionController {

    private final AdminEntityDeletionService deletionService;

    public AdminDeletionController(AdminEntityDeletionService deletionService) {
        this.deletionService = deletionService;
    }

    @PostMapping("/users/{id}/deletion")
    public ApiResponse deleteUser(@PathVariable Long id,
                                  @Valid @RequestBody AdminEntityDeletionRequest request,
                                  Authentication authentication) {
        return ApiResponse.ok(deletionService.deleteUser(id, request, authentication.getName()), null);
    }

    @PostMapping("/institutions/{id}/deletion")
    public ApiResponse deleteInstitution(@PathVariable Long id,
                                         @Valid @RequestBody AdminEntityDeletionRequest request,
                                         Authentication authentication) {
        return ApiResponse.ok(deletionService.deleteInstitution(id, request, authentication.getName()), null);
    }

    @PostMapping("/providers/{id}/deletion")
    public ApiResponse deleteProvider(@PathVariable Long id,
                                      @Valid @RequestBody AdminEntityDeletionRequest request,
                                      Authentication authentication) {
        return ApiResponse.ok(deletionService.deleteProvider(id, request, authentication.getName()), null);
    }
}
