package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.VerificationStatus;

import java.util.List;

/**
 * Public, publishable provider profile. Identity, qualification and verification
 * document details are deliberately excluded.
 */
public record ProviderDetailView(
        Long id,
        String name,
        String affiliation,
        String serviceType,
        String specialisation,
        VerificationStatus verificationStatus,
        String mode,
        String location,
        String serviceCharge,
        Integer responseDeadlineHours,
        String cancellationRule,
        Integer minLeadTimeHours,
        Integer cancellationCutoffHours,
        String noShowRule,
        Integer noShowRestrictionHours,
        Integer availableSlots,
        boolean hasAvailableSlots,
        String biography,
        String certifications,
        Integer experienceYears,
        String languages,
        String publicDescription,
        String timezone,
        List<ProviderOfferingView> offerings
) {
    /** Backward-compatible constructor for existing callers. */
    public ProviderDetailView(Long id, String name, String affiliation, String serviceType,
                              String specialisation, VerificationStatus verificationStatus,
                              String mode, String location, String serviceCharge,
                              Integer responseDeadlineHours, String cancellationRule,
                              Integer minLeadTimeHours, Integer cancellationCutoffHours,
                              String noShowRule, Integer noShowRestrictionHours,
                              Integer availableSlots, boolean hasAvailableSlots) {
        this(id, name, affiliation, serviceType, specialisation, verificationStatus, mode,
                location, serviceCharge, responseDeadlineHours, cancellationRule,
                minLeadTimeHours, cancellationCutoffHours, noShowRule, noShowRestrictionHours,
                availableSlots, hasAvailableSlots, null, null, null, null, null, "UTC", List.of());
    }

    /** Template compatibility alias. */
    public String serviceMode() {
        return mode;
    }
}
