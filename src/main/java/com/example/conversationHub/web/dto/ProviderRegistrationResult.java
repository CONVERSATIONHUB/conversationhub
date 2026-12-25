package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceCategory;

/** One-time response returned only by the successful provider registration operation. */
public record ProviderRegistrationResult(ServiceCategory category, String temporaryPassword) {
}
