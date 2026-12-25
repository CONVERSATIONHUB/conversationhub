package com.example.conversationHub.service;

import com.example.conversationHub.domain.enums.VerificationChannel;

public interface IdentityNotificationService {

    boolean isConfiguredFor(VerificationChannel channel);

    void sendVerificationCode(Long challengeId, VerificationChannel channel, String destination,
                              String code, long expiresInSeconds);

    void sendPasswordResetToken(VerificationChannel channel, String destination, String token,
                                long expiresInSeconds);

    void sendTemporaryPassword(String destination, String temporaryPassword);
}
