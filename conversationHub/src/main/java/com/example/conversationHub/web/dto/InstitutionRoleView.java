package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionPermission;

import java.util.Set;

public record InstitutionRoleView(
        Long id,
        Long institutionId,
        String name,
        String description,
        String systemKey,
        boolean protectedRole,
        boolean active,
        Set<InstitutionPermission> permissions
) {
}
