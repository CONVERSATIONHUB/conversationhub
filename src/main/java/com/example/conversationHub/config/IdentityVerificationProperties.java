package com.example.conversationHub.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class IdentityVerificationProperties {

    private final boolean enabled;

    public IdentityVerificationProperties(
            @Value("${app.identity.verification.enabled:false}") boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
