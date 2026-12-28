package com.example.conversationHub.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.example.conversationHub.security.RequestSourceResolver;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Locale;

/** HMAC-only key derivation and policy for the shared database-backed limiter. */
@Component
public class AuthenticationRateLimiter {
    private final RateLimitBucketStore store;
    private final RequestSourceResolver sourceResolver;
    private final byte[] hmacSecret;
    private final int defaultMaxRequests;
    private final long defaultWindowSeconds;
    private final int loginAccountSourceMax;
    private final int loginSourceMax;
    private final int deliverySourceMax;
    private final int sensitiveSourceMax;

    public AuthenticationRateLimiter(RateLimitBucketStore store,
            RequestSourceResolver sourceResolver,
            @Value("${app.auth.rate-limit.hmac-secret:}") String secret,
            @Value("${app.auth.rate-limit.max-requests:3}") int defaultMaxRequests,
            @Value("${app.auth.rate-limit.window-seconds:900}") long defaultWindowSeconds,
            @Value("${app.auth.rate-limit.login-account-source-max:10}") int loginAccountSourceMax,
            @Value("${app.auth.rate-limit.login-source-max:60}") int loginSourceMax,
            @Value("${app.auth.rate-limit.delivery-source-max:30}") int deliverySourceMax,
            @Value("${app.auth.rate-limit.sensitive-source-max:60}") int sensitiveSourceMax) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("APP_AUTH_RATE_LIMIT_HMAC_SECRET must contain at least 32 UTF-8 bytes");
        }
        if (defaultMaxRequests < 1 || defaultWindowSeconds < 1 || loginAccountSourceMax < 1
                || loginSourceMax < 1 || deliverySourceMax < 1 || sensitiveSourceMax < 1) {
            throw new IllegalArgumentException("Authentication rate-limit settings must be positive");
        }
        this.store = store;
        this.sourceResolver = sourceResolver;
        this.hmacSecret = secret.getBytes(StandardCharsets.UTF_8);
        this.defaultMaxRequests = defaultMaxRequests;
        this.defaultWindowSeconds = defaultWindowSeconds;
        this.loginAccountSourceMax = loginAccountSourceMax;
        this.loginSourceMax = loginSourceMax;
        this.deliverySourceMax = deliverySourceMax;
        this.sensitiveSourceMax = sensitiveSourceMax;
    }

    /** Subject-scoped limit plus a broader source limit to prevent identifier rotation. */
    public void consume(String operation, String subject, String source) {
        long retry = consumeKey("subject", operation, subject, source, defaultMaxRequests, defaultWindowSeconds);
        if (retry > 0) throw new RateLimitExceededException(retry);
        retry = consumeKey("source", "auth-delivery", "", source, deliverySourceMax, defaultWindowSeconds);
        if (retry > 0) throw new RateLimitExceededException(retry);
    }

    public void consume(String operation, String subject) {
        consume(operation, subject, sourceResolver.currentSource());
    }

    public void consumeSensitiveSource(String operation, String source) {
        long retry = consumeKey("source", operation, "", source, sensitiveSourceMax, defaultWindowSeconds);
        if (retry > 0) throw new RateLimitExceededException(retry);
    }

    public void consumeSensitiveSource(String operation) {
        consumeSensitiveSource(operation, sourceResolver.currentSource());
    }

    public long loginRetryAfter(String username, String source) {
        long accountRetry = retryFor("login-account-source", "login", username, source, loginAccountSourceMax);
        long sourceRetry = retryFor("login-source", "login", "", source, loginSourceMax);
        return Math.max(accountRetry, sourceRetry);
    }

    /** Records an authentication attempt across form and HTTP Basic login. */
    public long recordLoginAttempt(String username, String source) {
        long accountRetry = consumeKey("login-account-source", "login", username, source,
                loginAccountSourceMax, defaultWindowSeconds);
        if (accountRetry > 0) return accountRetry;
        return consumeKey("login-source", "login", "", source, loginSourceMax, defaultWindowSeconds);
    }

    private long retryFor(String dimension, String operation, String subject, String source, int max) {
        return store.retryAfterIfLimited(key(dimension, operation, subject, source), max);
    }

    private long consumeKey(String dimension, String operation, String subject, String source,
                            int max, long windowSeconds) {
        String key = key(dimension, operation, subject, source);
        int shard = Integer.parseInt(key.substring(0, 2), 16) % RateLimitBucketStore.SHARD_COUNT;
        return store.consume(key, shard, max, windowSeconds);
    }

    private String key(String dimension, String operation, String subject, String source) {
        String input = normalize(dimension) + "\u0000" + normalize(operation) + "\u0000"
                + normalize(subject) + "\u0000" + normalize(source);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacSecret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", ex);
        }
    }

    static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
