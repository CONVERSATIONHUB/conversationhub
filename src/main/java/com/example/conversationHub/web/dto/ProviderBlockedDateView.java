package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.ProviderBlockedDate;

import java.time.LocalDate;
import java.time.LocalTime;

public record ProviderBlockedDateView(
        Long id,
        LocalDate blockedDate,
        LocalTime startTime,
        LocalTime endTime,
        String reason
) {
    public static ProviderBlockedDateView from(ProviderBlockedDate entity) {
        return new ProviderBlockedDateView(entity.getId(), entity.getBlockedDate(),
                entity.getStartTime(), entity.getEndTime(), entity.getReason());
    }
}
