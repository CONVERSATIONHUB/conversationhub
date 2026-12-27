package com.example.conversationHub.web.controller;

import com.example.conversationHub.service.ProviderBlockedDateService;
import com.example.conversationHub.service.ProviderOfferingService;
import com.example.conversationHub.service.ProviderProfileService;
import com.example.conversationHub.web.dto.ApiResponse;
import com.example.conversationHub.web.dto.ProviderBlockedDateRequest;
import com.example.conversationHub.web.dto.ProviderOfferingRequest;
import com.example.conversationHub.web.dto.ProviderUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/providers")
public class ProviderProfileController {

    private final ProviderProfileService providerProfileService;
    private final ProviderOfferingService offeringService;
    private final ProviderBlockedDateService blockedDateService;

    public ProviderProfileController(ProviderProfileService providerProfileService,
                                     ProviderOfferingService offeringService,
                                     ProviderBlockedDateService blockedDateService) {
        this.providerProfileService = providerProfileService;
        this.offeringService = offeringService;
        this.blockedDateService = blockedDateService;
    }

    @GetMapping("/me")
    public ApiResponse me(Authentication authentication) {
        return ApiResponse.ok("Provider profile retrieved",
                providerProfileService.getOwnProfile(authentication.getName()));
    }

    @PutMapping("/me")
    public ApiResponse updateMe(Authentication authentication,
                                @Valid @RequestBody ProviderUpdateRequest request) {
        providerProfileService.updateOwnProfile(authentication.getName(), request);
        return ApiResponse.ok("Provider profile updated", null);
    }

    @GetMapping("/me/stats")
    public ApiResponse stats(Authentication authentication) {
        return ApiResponse.ok("Provider statistics retrieved",
                providerProfileService.getOwnStats(authentication.getName()));
    }

    @GetMapping("/me/services")
    public ApiResponse listOfferings(Authentication authentication) {
        return ApiResponse.ok("Provider services retrieved",
                offeringService.listOwnOfferings(authentication.getName()));
    }

    @PostMapping("/me/services")
    public ResponseEntity<ApiResponse> createOffering(Authentication authentication,
                                                      @Valid @RequestBody ProviderOfferingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Provider service created",
                        offeringService.createOffering(authentication.getName(), request)));
    }

    @PutMapping("/me/services/{offeringId}")
    public ApiResponse updateOffering(Authentication authentication,
                                      @PathVariable Long offeringId,
                                      @Valid @RequestBody ProviderOfferingRequest request) {
        return ApiResponse.ok("Provider service updated",
                offeringService.updateOffering(authentication.getName(), offeringId, request));
    }

    @PatchMapping("/me/services/{offeringId}/active")
    public ApiResponse setOfferingActive(Authentication authentication,
                                         @PathVariable Long offeringId,
                                         @RequestBody Map<String, Boolean> body) {
        boolean active = Boolean.TRUE.equals(body.get("active"));
        return ApiResponse.ok(active ? "Provider service activated" : "Provider service deactivated",
                offeringService.setOfferingActive(authentication.getName(), offeringId, active));
    }

    @GetMapping("/{providerId}/blocked-dates")
    public ApiResponse listBlockedDates(@PathVariable Long providerId, Authentication authentication) {
        return ApiResponse.ok("Unavailable dates retrieved",
                blockedDateService.list(providerId, authentication.getName()));
    }

    @PostMapping("/{providerId}/blocked-dates")
    public ResponseEntity<ApiResponse> addBlockedDate(@PathVariable Long providerId,
                                                      Authentication authentication,
                                                      @Valid @RequestBody ProviderBlockedDateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Unavailable date added",
                        blockedDateService.add(providerId, authentication.getName(), request)));
    }

    @DeleteMapping("/{providerId}/blocked-dates/{blockedDateId}")
    public ApiResponse removeBlockedDate(@PathVariable Long providerId,
                                         @PathVariable Long blockedDateId,
                                         Authentication authentication) {
        blockedDateService.remove(providerId, blockedDateId, authentication.getName());
        return ApiResponse.ok("Unavailable date removed", null);
    }

    @PostMapping("/{providerId}/deactivate")
    public ApiResponse deactivate(@PathVariable Long providerId, Authentication authentication) {
        providerProfileService.deactivateOwnProvider(providerId, authentication.getName());
        return ApiResponse.ok("Provider deactivated", null);
    }
}
