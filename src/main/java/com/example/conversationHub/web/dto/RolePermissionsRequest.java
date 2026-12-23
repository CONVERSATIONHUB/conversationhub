package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionPermission;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

public record RolePermissionsRequest(
        @NotNull(message = "Permissions are required")
        Set<InstitutionPermission> permissions
) {
}
