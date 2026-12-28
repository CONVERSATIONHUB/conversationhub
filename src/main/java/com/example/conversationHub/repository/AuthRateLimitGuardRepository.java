package com.example.conversationHub.repository;

import com.example.conversationHub.domain.AuthRateLimitGuard;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AuthRateLimitGuardRepository extends JpaRepository<AuthRateLimitGuard, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select guard from AuthRateLimitGuard guard where guard.shardId = :shardId")
    Optional<AuthRateLimitGuard> findForUpdate(@Param("shardId") Integer shardId);
}
