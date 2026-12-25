package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;

public record ProviderDeletionTargetView(
        Long id,
        boolean institutionAffiliated,
        ProviderLifecycleStatus lifecycleStatus
) {
}
