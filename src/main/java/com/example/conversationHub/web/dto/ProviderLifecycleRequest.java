package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProviderLifecycleRequest(
        @NotNull ProviderLifecycleStatus status,
        @Size(max = 1000) String reason
) {
}
