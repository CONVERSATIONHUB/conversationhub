package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.AdminDeletionType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminEntityDeletionRequest(
        @NotNull AdminDeletionType deletionType,
        @Size(max = 1000) String reason
) {
}
