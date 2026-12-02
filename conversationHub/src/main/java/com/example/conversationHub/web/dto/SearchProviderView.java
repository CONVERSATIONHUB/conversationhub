package com.example.conversationHub.web.dto;

public record SearchProviderView(
        Long id,
        String name,
        String specialisation,
        String serviceType,
        String institutionName,
        String location,
        Long serviceId,
        Long institutionId,
        boolean available
) {
}
