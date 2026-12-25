package com.example.conversationHub.config;

import com.example.conversationHub.service.IdentityNotificationService;
import com.example.conversationHub.service.UnconfiguredIdentityNotificationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class IdentityNotificationConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdentityNotificationService.class)
    IdentityNotificationService unconfiguredIdentityNotificationService() {
        return new UnconfiguredIdentityNotificationService();
    }
}
