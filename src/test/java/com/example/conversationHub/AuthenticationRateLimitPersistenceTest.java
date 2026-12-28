package com.example.conversationHub;

import com.example.conversationHub.domain.AuthRateLimitBucket;
import com.example.conversationHub.repository.AuthRateLimitBucketRepository;
import com.example.conversationHub.security.RequestSourceResolver;
import com.example.conversationHub.service.AuthenticationRateLimiter;
import com.example.conversationHub.service.RateLimitBucketStore;
import com.example.conversationHub.service.RateLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
class AuthenticationRateLimitPersistenceTest {
    private static final String TEST_SECRET = "conversation-hub-test-key-32-bytes-minimum";
    @Autowired private RateLimitBucketStore store;
    @Autowired private AuthRateLimitBucketRepository buckets;
    @Autowired private RequestSourceResolver sourceResolver;
    @Autowired private AuthenticationRateLimiter limiter;

    @Test
    void concurrentInstancesShareAtomicBucketAndKeepConfiguredMaximum() throws Exception {
        String key = "a".repeat(64);
        int shard = 42;
        var pool = Executors.newFixedThreadPool(12);
        try {
            List<Callable<Long>> calls = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                calls.add(() -> store.consume(key, shard, 5, 900));
            }
            long accepted = pool.invokeAll(calls).stream()
                    .mapToLong(future -> {
                        try { return future.get(); } catch (Exception ex) { throw new RuntimeException(ex); }
                    }).filter(retry -> retry == 0).count();
            assertThat(accepted).isEqualTo(5);
            assertThat(buckets.findById(key).orElseThrow().getRequestCount()).isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void limitSurvivesLimiterRecreationAndIdentifierNormalization() {
        String suffix = Long.toHexString(System.nanoTime());
        AuthenticationRateLimiter first = limiter(1);
        AuthenticationRateLimiter second = limiter(1);
        first.consume("password-reset", " Person@Example.test " , "source-" + suffix);
        assertThatThrownBy(() -> second.consume("password-reset", "person@example.TEST", "source-" + suffix))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void loginAccountAndSourceBucketReturnsRetryAfterAtItsConfiguredLimit() {
        String source = "login-test-" + System.nanoTime();
        AuthenticationRateLimiter loginLimiter = new AuthenticationRateLimiter(store, sourceResolver,
                TEST_SECRET, 3, 900, 3, 60, 1000, 60);
        for (int i = 0; i < 3; i++) loginLimiter.recordLoginAttempt("Account@Example.test", source);
        assertThat(loginLimiter.loginRetryAfter("account@example.TEST", source)).isPositive();
    }

    @Test
    void expiredBucketCanBeReusedInsteadOfAccumulating() {
        String key = "b".repeat(64);
        assertThat(store.consume(key, 43, 1, 900)).isZero();
        AuthRateLimitBucket row = buckets.findById(key).orElseThrow();
        row.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(2));
        buckets.saveAndFlush(row);
        assertThat(store.consume(key, 43, 1, 900)).isZero();
        assertThat(buckets.findById(key).orElseThrow().getRequestCount()).isEqualTo(1);
    }

    @Test
    void hmacStorageDoesNotContainRawIdentifierAndSourceLimitCatchesIdentifierRotation() {
        String source = "rotation-" + System.nanoTime();
        for (int i = 0; i < 30; i++) {
            limiter.consume("verification", "different-user-" + i + "@example.test", source);
        }
        assertThatThrownBy(() -> limiter.consume("verification", "another-user@example.test", source))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(buckets.findAll().stream().map(AuthRateLimitBucket::getBucketKey)
                .anyMatch(key -> key.contains("different-user"))).isFalse();
    }

    @Test
    void v8UsesMySqlInnoDbAndContainsNoCredentialColumnsWithoutExecutingMigration() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/"
                + "V8__database_backed_authentication_rate_limits.sql")).toLowerCase();
        assertThat(sql).contains("engine=innodb", "create table auth_rate_limit_guard",
                "create table auth_rate_limit_bucket", "insert into auth_rate_limit_guard",
                "key ix_auth_rate_limit_shard_expiry", "bucket_key char(64)");
        assertThat(sql).doesNotContain("password", "verification_code", "reset_token", "email varchar", "phone varchar");
    }

    private AuthenticationRateLimiter limiter(int subjectMax) {
        return new AuthenticationRateLimiter(store, sourceResolver, TEST_SECRET, subjectMax,
                900, 10, 60, 1000, 60);
    }
}
