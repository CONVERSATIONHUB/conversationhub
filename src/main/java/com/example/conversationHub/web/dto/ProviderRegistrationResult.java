package com.example.conversationHub.web.dto;

/** One-time result for provisioning an active provider account. */
public record ProviderRegistrationResult(
        String providerName,
        String loginIdentifier,
        String temporaryPassword
) {
    @Override
    public String toString() {
        return "ProviderRegistrationResult[providerName=" + providerName
                + ", loginIdentifier=" + loginIdentifier
                + ", temporaryPassword=[REDACTED]]";
    }
}
