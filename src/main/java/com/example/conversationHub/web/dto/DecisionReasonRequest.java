package com.example.conversationHub.web.dto;

import jakarta.validation.constraints.Size;

public record DecisionReasonRequest(
        @Size(max = 1000) String reason
) {
}
