package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.VerificationStatus;

import java.math.BigDecimal;

public record ProviderView(
        Long id,
        String name,
        String specialisation,
        ServiceMode serviceMode,
        VerificationStatus verificationStatus,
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
    /** Backward-compatible constructor for existing callers. */
    public ProviderView(Long id, String name, String specialisation, ServiceMode serviceMode,
                        VerificationStatus verificationStatus, Integer responseDeadlineHours,
                        String cancellationRule, String serviceType, String affiliation,
                        String location, String serviceCharge, String mode,
                        Integer availableSlots, boolean hasAvailableSlots) {
        this(id, name, specialisation, serviceMode, verificationStatus, responseDeadlineHours,
                cancellationRule, serviceType, affiliation, location, serviceCharge, mode,
                availableSlots, hasAvailableSlots, false, null, null);
    }

    /** Template compatibility alias. */
    public String institutionName() {
        return affiliation;
    }

    /** Template compatibility alias. */
    public boolean available() {
        return hasAvailableSlots;
    }
}
