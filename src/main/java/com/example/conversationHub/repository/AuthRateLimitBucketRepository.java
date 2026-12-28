package com.example.conversationHub.repository;

import com.example.conversationHub.domain.AuthRateLimitBucket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthRateLimitBucketRepository extends JpaRepository<AuthRateLimitBucket, String> {

    long countByShardId(Integer shardId);

    @Query("select min(bucket.expiresAt) from AuthRateLimitBucket bucket "
            + "where bucket.shardId = :shardId and bucket.expiresAt > :now")
    Optional<LocalDateTime> findNextExpiry(@Param("shardId") Integer shardId,
                                           @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from AuthRateLimitBucket bucket where bucket.shardId = :shardId "
            + "and bucket.expiresAt <= :now")
    int deleteExpiredForShard(@Param("shardId") Integer shardId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from AuthRateLimitBucket bucket where bucket.expiresAt <= :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
