package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionPermission;

public record PermissionView(
        InstitutionPermission code,
        String label,
        String description,
        InstitutionPermission.PermissionScope scope
) {
}
