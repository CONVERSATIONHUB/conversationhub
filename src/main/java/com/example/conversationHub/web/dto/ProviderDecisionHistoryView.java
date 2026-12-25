package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.VerificationDecision;

import java.time.LocalDateTime;

public record ProviderDecisionHistoryView(
        Long id,
        VerificationDecision decision,
        Long decidedByUserId,
        String decisionReason,
        LocalDateTime decidedAt,
        LocalDateTime createdAt
) {
}
