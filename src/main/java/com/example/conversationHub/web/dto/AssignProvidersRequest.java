package com.example.conversationHub.web.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AssignProvidersRequest(
        @NotNull(message = "Provider list is required")
        List<Long> providerIds
) {
}
