package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.VerificationStatus;

public record ProviderOwnProfileView(
        Long id,
        String name,
        String specialisation,
        String biography,
        String qualifications,
        String certifications,
        Integer experienceYears,
        String languages,
        String publicDescription,
        String location,
        String timezone,
        ServiceCategory category,
        String serviceType,
        ServiceMode serviceMode,
        VerificationStatus verificationStatus,
        ProviderLifecycleStatus lifecycleStatus,
        boolean active,
        boolean published,
        boolean pendingReverification,
        String latestDecisionReason,
        Integer responseDeadlineHours,
        String cancellationRule,
        Integer minLeadTimeHours,
        Integer cancellationCutoffHours,
        String noShowRule,
        Integer noShowRestrictionHours,
        String identityDetails
) {
}
