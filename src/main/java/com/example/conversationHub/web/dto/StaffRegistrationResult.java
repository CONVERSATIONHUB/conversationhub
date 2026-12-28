package com.example.conversationHub.web.dto;

/** Transient response returned only by the successful staff-registration request. */
public record StaffRegistrationResult(
        Long staffUserId,
        String name,
        String loginIdentifier,
        String temporaryPassword
) {

    @Override
    public String toString() {
        return "StaffRegistrationResult[staffUserId=" + staffUserId
                + ", name=" + name
                + ", loginIdentifier=" + loginIdentifier
                + ", temporaryPassword=[REDACTED]]";
    }
}
