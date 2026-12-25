package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ProviderRegistrationSource;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.VerificationStatus;

public record AdminProviderView(
        Long id,
        String name,
        ServiceCategory category,
        String serviceType,
        ProviderRegistrationSource registrationSource,
        ProviderLifecycleStatus lifecycleStatus,
        VerificationStatus verificationStatus,
        boolean active,
        boolean published,
        boolean pendingReverification,
        Long registeredByUserId
) {
}
