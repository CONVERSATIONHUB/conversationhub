package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceMode;

/** Provider fields returned only to institution members authorized to manage providers. */
public record InstitutionalProviderEditView(
        Long id,
        String name,
        String specialisation,
        Long serviceId,
        ServiceMode serviceMode,
        String location,
        Integer responseDeadlineHours,
        String cancellationRule,
        Integer minLeadTimeHours,
        Integer cancellationCutoffHours,
        String noShowRule,
        Integer noShowRestrictionHours,
        String identityDetails,
        String qualifications,
        String biography,
        String certifications,
        Integer experienceYears,
        String languages,
        String publicDescription,
        String timezone
) {
}
