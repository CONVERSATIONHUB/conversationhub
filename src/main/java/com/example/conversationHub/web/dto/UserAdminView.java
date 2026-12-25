package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.AccountType;

public record UserAdminView(
        Long id,
        AccountType accountType,
        String role,
        boolean verified,
        boolean active,
        boolean institutionLinked,
        boolean providerLinked
) {
}
