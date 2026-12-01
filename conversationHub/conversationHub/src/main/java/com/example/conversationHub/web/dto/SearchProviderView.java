package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceCategory;

import java.time.LocalDateTime;

public record SearchProviderView(
        Long id,
        Long serviceId,
        Long institutionId,
        String name,
        String specialisation,
        String serviceType,
        ServiceCategory category,
        String institutionName,
        String location,
        boolean available,
        LocalDateTime nextAvailable
) {
}
