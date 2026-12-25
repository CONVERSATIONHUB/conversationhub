package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.ProviderBlockedDate;

import java.time.LocalDate;

public record ProviderBlockedDateView(
        Long id,
        LocalDate blockedDate,
        String reason
) {
    public static ProviderBlockedDateView from(ProviderBlockedDate entity) {
        return new ProviderBlockedDateView(entity.getId(), entity.getBlockedDate(), entity.getReason());
    }
}
