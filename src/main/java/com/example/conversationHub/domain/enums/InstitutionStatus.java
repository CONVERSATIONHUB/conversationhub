package com.example.conversationHub.domain.enums;

public enum InstitutionStatus {
    PENDING,
    APPROVED,
    ACTIVE,
    SUSPENDED,
    REJECTED;

    /** APPROVED remains operational for existing rows; new registrations use ACTIVE. */
    public boolean isOperational() {
        return this == ACTIVE || this == APPROVED;
    }
}
