package com.example.conversationHub.service;

import com.example.conversationHub.web.dto.ProviderOwnProfileView;
import com.example.conversationHub.web.dto.ProviderStatsView;
import com.example.conversationHub.web.dto.ProviderUpdateRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service entry point for provider profile management. Profile state transitions and
 * audits are centralised in ProviderManagementService so that manager and provider edits
 * follow the same pending re-verification rules.
 */
@Service
@Transactional
public class ProviderProfileService {

    private final ProviderManagementService providerManagementService;

    public ProviderProfileService(ProviderManagementService providerManagementService) {
        this.providerManagementService = providerManagementService;
    }

    @Transactional(readOnly = true)
    public ProviderOwnProfileView getOwnProfile(String username) {
        return providerManagementService.getOwnProviderProfile(username);
    }

    @Transactional(readOnly = true)
    public ProviderStatsView getOwnStats(String username) {
        return providerManagementService.getOwnProviderStats(username);
    }

    public void updateOwnProfile(String username, ProviderUpdateRequest request) {
        providerManagementService.updateOwnProvider(username, request);
    }

    public void resubmitOwnProfile(String username, ProviderUpdateRequest request) {
        providerManagementService.resubmitIndependentProvider(username, request);
    }

    public void deactivateOwnProvider(Long providerId, String username) {
        providerManagementService.deactivateProvider(providerId, username);
    }
}
