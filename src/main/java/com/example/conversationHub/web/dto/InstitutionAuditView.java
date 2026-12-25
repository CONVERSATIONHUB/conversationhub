package com.example.conversationHub.web.dto;

import java.time.LocalDateTime;

public record InstitutionAuditView(
        Long id,
        String action,
        String entityType,
        Long entityId,
        String actorName,
        LocalDateTime performedAt
) {
}
