package com.example.conversationHub.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ProviderBlockedDateRequest(
        @NotNull(message = "Date is required")
        LocalDate blockedDate,

        @Size(max = 255, message = "Reason must not exceed 255 characters")
        String reason
) {
}
