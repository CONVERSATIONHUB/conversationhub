package com.example.conversationHub.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;

import java.time.LocalDate;
import java.time.LocalTime;

public record ProviderBlockedDateRequest(
        @NotNull(message = "Date is required")
        LocalDate blockedDate,

        LocalTime startTime,

        LocalTime endTime,

        @Size(max = 255, message = "Reason must not exceed 255 characters")
        String reason
) {

    public ProviderBlockedDateRequest(LocalDate blockedDate, String reason) {
        this(blockedDate, null, null, reason);
    }

    @AssertTrue(message = "Both start and end time must be provided for a time block")
    public boolean isTimeRangeValid() {
        return (startTime == null && endTime == null)
                || (startTime != null && endTime != null && endTime.isAfter(startTime));
    }
}
