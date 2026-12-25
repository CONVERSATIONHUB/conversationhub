package com.example.conversationHub.domain.enums;

public enum InstitutionType {
    GOVERNMENT("Government"),
    EDUCATION("Education"),
    HEALTHCARE("Healthcare"),
    COMPANY("Company"),
    OTHER("Other");

    private final String displayName;

    InstitutionType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
