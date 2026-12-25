package com.example.conversationHub.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;

@Component
public class AuthenticationRateLimiter {

    private static final int MAX_BUCKETS = 10_000;

    private final Map<String, Window> windows = new HashMap<>();
    private final Clock clock;
    private final int maxRequests;
    private final long windowMillis;

    @Autowired
    public AuthenticationRateLimiter(
            @Value("${app.auth.rate-limit.max-requests:3}") int maxRequests,
            @Value("${app.auth.rate-limit.window-seconds:900}") long windowSeconds) {
        this(maxRequests, windowSeconds, Clock.systemUTC());
    }

    public AuthenticationRateLimiter(int maxRequests, long windowSeconds, Clock clock) {
        if (maxRequests < 1 || windowSeconds < 1) {
            throw new IllegalArgumentException("Authentication rate-limit settings must be positive");
        }
        this.maxRequests = maxRequests;
        this.windowMillis = Math.multiplyExact(windowSeconds, 1_000L);
        this.clock = clock;
    }

    public synchronized void consume(String operation, String subject) {
        long now = clock.millis();
        String key = digest(operation + ":" + normalize(subject));
        Window window = windows.get(key);
        if (window == null || now >= window.startedAt + windowMillis) {
            if (windows.size() >= MAX_BUCKETS) {
                removeExpired(now);
            }
            if (windows.size() >= MAX_BUCKETS) {
                throw new RateLimitExceededException();
            }
            windows.put(key, new Window(now, 1));
            return;
        }
        if (window.requests >= maxRequests) {
            throw new RateLimitExceededException();
        }
        window.requests++;
    }

    private void removeExpired(long now) {
        Iterator<Window> iterator = windows.values().iterator();
        while (iterator.hasNext()) {
            if (now >= iterator.next().startedAt + windowMillis) {
                iterator.remove();
            }
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static final class Window {
        private final long startedAt;
        private int requests;

        private Window(long startedAt, int requests) {
            this.startedAt = startedAt;
            this.requests = requests;
        }
    }
}
