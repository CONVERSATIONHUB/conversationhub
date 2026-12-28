package com.example.conversationHub.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class RateLimitClockConfig {
    @Bean
    public Clock authenticationRateLimitClock() {
        return Clock.systemUTC();
    }
}
