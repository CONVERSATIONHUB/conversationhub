package com.example.conversationHub.domain.enums;

public enum AccountType {
    GUEST,
    SEEKER,
    APPOINTMENT_OFFICER,
    CENTER_MANAGER,
    /** Retained only to read historical database rows; cannot be assigned to new accounts. */
    @Deprecated
    INSTITUTIONAL_PROVIDER,
    INDEPENDENT_PROVIDER,
    MAIN_ADMIN
}
