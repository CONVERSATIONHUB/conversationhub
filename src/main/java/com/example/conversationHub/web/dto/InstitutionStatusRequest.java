package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InstitutionStatusRequest(
        @NotNull(message = "Status is required")
        InstitutionStatus status,
        @Size(max = 1000) String reason
) {
}
