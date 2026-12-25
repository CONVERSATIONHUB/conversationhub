package com.example.conversationHub.web.dto;

import java.time.LocalDateTime;

public record InstitutionDecisionHistoryView(
        Long id,
        String action,
        Long actorUserId,
        String reason,
        LocalDateTime performedAt
) {
}
