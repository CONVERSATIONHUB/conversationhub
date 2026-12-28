package com.example.conversationHub.service;

import com.example.conversationHub.domain.AuthRateLimitBucket;
import com.example.conversationHub.repository.AuthRateLimitBucketRepository;
import com.example.conversationHub.repository.AuthRateLimitGuardRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** Database-serialized fixed-window buckets shared by every application instance. */
@Service
public class RateLimitBucketStore {

    public static final int SHARD_COUNT = 64;

    private final AuthRateLimitBucketRepository buckets;
    private final AuthRateLimitGuardRepository guards;
    private final Clock clock;
    private final int maxBucketsPerShard;

    public RateLimitBucketStore(AuthRateLimitBucketRepository buckets,
                                AuthRateLimitGuardRepository guards,
                                Clock clock,
                                @Value("${app.auth.rate-limit.max-buckets-per-shard:256}") int maxBucketsPerShard) {
        this.buckets = buckets;
        this.guards = guards;
        this.clock = clock;
        if (maxBucketsPerShard < 1) {
            throw new IllegalArgumentException("Rate-limit bucket capacity must be positive");
        }
        this.maxBucketsPerShard = maxBucketsPerShard;
    }

    /** Returns zero when accepted, otherwise seconds until the active window/capacity can recover. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long consume(String key, int shardId, int maxRequests, long windowSeconds) {
        LocalDateTime now = now();
        guards.findForUpdate(shardId)
                .orElseThrow(() -> new IllegalStateException("Rate-limit guard rows are missing; apply V8"));

        AuthRateLimitBucket bucket = buckets.findById(key).orElse(null);
        if (bucket != null && bucket.getExpiresAt().isAfter(now)) {
            if (bucket.getRequestCount() >= maxRequests) {
                return retryAfter(now, bucket.getExpiresAt());
            }
            bucket.setRequestCount(bucket.getRequestCount() + 1);
            buckets.save(bucket);
            return 0;
        }

        if (bucket == null) {
            if (buckets.countByShardId(shardId) >= maxBucketsPerShard) {
                buckets.deleteExpiredForShard(shardId, now);
                if (buckets.countByShardId(shardId) >= maxBucketsPerShard) {
                    LocalDateTime nextExpiry = buckets.findNextExpiry(shardId, now).orElse(now.plusSeconds(1));
                    return retryAfter(now, nextExpiry);
                }
            }
            bucket = new AuthRateLimitBucket();
            bucket.setBucketKey(key);
            bucket.setShardId(shardId);
        }
        bucket.setWindowStartedAt(now);
        bucket.setExpiresAt(now.plusSeconds(windowSeconds));
        bucket.setRequestCount(1);
        buckets.save(bucket);
        return 0;
    }

    @Transactional(readOnly = true)
    public long retryAfterIfLimited(String key, int maxRequests) {
        LocalDateTime now = now();
        return buckets.findById(key)
                .filter(bucket -> bucket.getExpiresAt().isAfter(now)
                        && bucket.getRequestCount() >= maxRequests)
                .map(bucket -> retryAfter(now, bucket.getExpiresAt()))
                .orElse(0L);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int purgeExpired() {
        return buckets.deleteExpired(now());
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private static long retryAfter(LocalDateTime now, LocalDateTime expiry) {
        return Math.max(1, Duration.between(now, expiry).toSeconds());
    }
}
