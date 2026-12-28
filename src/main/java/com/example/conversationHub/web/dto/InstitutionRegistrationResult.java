package com.example.conversationHub.web.dto;

/** Returned only to the Main Admin who created the institution. */
public record InstitutionRegistrationResult(
        Long institutionId,
        String institutionName,
        String loginIdentifier,
        String temporaryPassword
) {
    @Override
    public String toString() {
        return "InstitutionRegistrationResult[institutionId=" + institutionId
                + ", institutionName=" + institutionName
                + ", loginIdentifier=" + loginIdentifier
                + ", temporaryPassword=[REDACTED]]";
    }
}
