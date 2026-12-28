package com.example.conversationHub.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically removes expired HMAC buckets; per-shard admission also cleans at capacity. */
@Component
public class AuthRateLimitCleanup {
    private final RateLimitBucketStore store;

    public AuthRateLimitCleanup(RateLimitBucketStore store) {
        this.store = store;
    }

    @Scheduled(fixedDelayString = "${app.auth.rate-limit.cleanup-ms:60000}")
    public void cleanExpiredBuckets() {
        store.purgeExpired();
    }
}
