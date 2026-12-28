package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceCategory;

/** Minimal result for provisioning a pending provider account. */
public record ProviderRegistrationResult(
        ServiceCategory category,
        String providerName,
        String loginIdentifier,
        String temporaryPassword
) {
    @Override
    public String toString() {
        return "ProviderRegistrationResult[category=" + category
                + ", providerName=" + providerName
                + ", loginIdentifier=" + loginIdentifier
                + ", temporaryPassword=[REDACTED]]";
    }
}
