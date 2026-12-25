package com.example.conversationHub.domain.enums;

public enum ServiceCategory {
    INSTITUTIONAL("Institutional services"),
    HEALTHCARE("Healthcare"),
    COUNSELLING_COMFORTING("Counselling and comforting"),
    PASTORAL("Pastoral care");

    private final String displayName;

    ServiceCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
