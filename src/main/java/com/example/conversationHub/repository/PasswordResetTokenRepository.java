package com.example.conversationHub.repository;

import com.example.conversationHub.domain.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByReference(String reference);

    List<PasswordResetToken> findByUser_IdAndConsumedAtIsNull(Long userId);
}
