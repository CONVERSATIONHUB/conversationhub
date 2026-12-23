package com.example.conversationHub.web.dto;

import jakarta.validation.constraints.NotNull;

public record AssignRoleRequest(
        @NotNull(message = "Role is required")
        Long roleId
) {
}
