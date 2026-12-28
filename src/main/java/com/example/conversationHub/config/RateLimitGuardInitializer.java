package com.example.conversationHub.config;

import com.example.conversationHub.domain.AuthRateLimitGuard;
import com.example.conversationHub.repository.AuthRateLimitGuardRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Idempotent bootstrap for fresh-install/test schemas; V8 pre-seeds these in upgraded databases. */
@Component
public class RateLimitGuardInitializer {
    private final AuthRateLimitGuardRepository repository;

    public RateLimitGuardInitializer(AuthRateLimitGuardRepository repository) {
        this.repository = repository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void ensureGuardRows() {
        for (int shard = 0; shard < 64; shard++) {
            if (!repository.existsById(shard)) {
                AuthRateLimitGuard guard = new AuthRateLimitGuard();
                guard.setShardId(shard);
                repository.save(guard);
            }
        }
    }
}
