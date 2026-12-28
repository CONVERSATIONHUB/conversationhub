package com.example.conversationHub.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "auth_rate_limit_bucket", indexes = {
        @Index(name = "ix_auth_rate_limit_shard_expiry", columnList = "shard_id, expires_at")
})
@Getter
@Setter
@NoArgsConstructor
public class AuthRateLimitBucket {

    @Id
    @Column(name = "bucket_key", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String bucketKey;

    @Column(name = "shard_id", nullable = false)
    private Integer shardId;

    @Column(name = "window_started_at", nullable = false)
    private LocalDateTime windowStartedAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "request_count", nullable = false)
    private Integer requestCount;
}
