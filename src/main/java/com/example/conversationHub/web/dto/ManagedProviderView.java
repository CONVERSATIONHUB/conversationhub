package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;

public record ManagedProviderView(
        Long id,
        String name,
        ServiceCategory category,
        String serviceType,
        ServiceMode serviceMode,
        Integer responseDeadlineHours,
        String cancellationRule,
        String institutionName,
        boolean published,
        String location,
        Integer minLeadTimeHours,
        Integer cancellationCutoffHours,
        boolean active
) {
}
