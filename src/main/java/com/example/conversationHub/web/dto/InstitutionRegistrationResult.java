package com.example.conversationHub.web.dto;

/** Returned only to the Main Admin who created the institution. */
public record InstitutionRegistrationResult(
        Long institutionId,
        String managerPhone,
        String temporaryPassword
) {
}
