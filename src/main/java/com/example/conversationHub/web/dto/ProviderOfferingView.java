package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.ProviderServiceOffering;
import com.example.conversationHub.domain.enums.ServiceCategory;

import java.math.BigDecimal;

public record ProviderOfferingView(
        Long id,
        String name,
        String description,
        ServiceCategory category,
        Integer durationMinutes,
        BigDecimal price,
        String currency,
        boolean freeService,
        boolean active
) {
    public static ProviderOfferingView from(ProviderServiceOffering entity) {
        return new ProviderOfferingView(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getCategory(),
                entity.getDurationMinutes(),
                entity.getPrice(),
                entity.getCurrency(),
                entity.isFreeService(),
                entity.isActive()
        );
    }
}
