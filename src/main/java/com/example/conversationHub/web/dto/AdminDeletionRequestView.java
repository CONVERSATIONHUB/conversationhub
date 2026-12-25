package com.example.conversationHub.web.dto;

import java.time.LocalDateTime;

public record AdminDeletionRequestView(
        Long id,
        Long userId,
        String status,
        LocalDateTime requestedAt,
        LocalDateTime resolvedAt
) {
}
