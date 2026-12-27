package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceMode;

import java.math.BigDecimal;

public record ProviderView(
        Long id,
        String name,
        String specialisation,
        ServiceMode serviceMode,
        Integer responseDeadlineHours,
        String cancellationRule,
        String serviceType,
        String affiliation,
        String location,
        String serviceCharge,
        String mode,
        Integer availableSlots,
        boolean hasAvailableSlots,
        boolean hasFreeServices,
        BigDecimal minPrice,
        String currency
) {
    /** Template compatibility alias. */
    public String institutionName() {
        return affiliation;
    }

    /** Template compatibility alias. */
    public boolean available() {
        return hasAvailableSlots;
    }
}
