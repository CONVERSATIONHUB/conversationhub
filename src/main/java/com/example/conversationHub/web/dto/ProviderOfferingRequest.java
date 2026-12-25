package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProviderOfferingRequest(
        @NotBlank(message = "Service name is required")
        @Size(max = 150, message = "Service name must not exceed 150 characters")
        String name,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @NotNull(message = "Service category is required")
        ServiceCategory category,

        @NotNull(message = "Duration is required")
        @Min(value = 5, message = "Duration must be at least 5 minutes")
        Integer durationMinutes,

        @DecimalMin(value = "0.00", message = "Price cannot be negative")
        BigDecimal price,

        @Size(max = 10, message = "Currency must not exceed 10 characters")
        String currency,

        boolean freeService,

        Boolean active
) {
}
