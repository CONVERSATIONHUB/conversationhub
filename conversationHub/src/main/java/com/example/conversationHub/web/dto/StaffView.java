package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.AccountType;

import java.util.List;

public record StaffView(
        Long membershipId,
        Long id,
        String name,
        String phone,
        String email,
        AccountType accountType,
        boolean verified,
        boolean active,
        Long roleId,
        String roleName,
        List<Long> providerIds
) {
}
