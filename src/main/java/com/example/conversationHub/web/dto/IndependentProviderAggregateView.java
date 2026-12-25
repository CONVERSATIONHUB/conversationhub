package com.example.conversationHub.web.dto;

import java.util.Map;

/** Aggregate provider reporting only; contains no provider identifiers or personal information. */
public record IndependentProviderAggregateView(
        long totalProviders,
        long registeredByCurrentAdmin,
        Map<String, Long> byCategory,
        Map<String, Long> byVerificationStatus
) {
}
