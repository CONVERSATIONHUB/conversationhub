package com.example.conversationHub.web.dto;

import java.util.List;

/**
 * Public, active provider profile. Identity and private evidence are deliberately excluded.
 */
public record ProviderDetailView(
        Long id,
        String name,
        String affiliation,
        String serviceType,
        String specialisation,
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
    /** Template compatibility alias. */
    public String serviceMode() {
        return mode;
    }
}
