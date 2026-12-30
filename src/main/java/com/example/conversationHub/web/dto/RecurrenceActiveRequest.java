package com.example.conversationHub.web.dto;

import jakarta.validation.constraints.NotNull;

public record RecurrenceActiveRequest(@NotNull Boolean active) {
}
