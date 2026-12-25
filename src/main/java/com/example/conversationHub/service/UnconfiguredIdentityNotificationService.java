package com.example.conversationHub.service;

import com.example.conversationHub.domain.enums.VerificationChannel;

public class UnconfiguredIdentityNotificationService implements IdentityNotificationService {

    @Override
    public boolean isConfiguredFor(VerificationChannel channel) {
        return false;
    }

    @Override
    public void sendVerificationCode(Long challengeId, VerificationChannel channel,
                                     String destination, String code, long expiresInSeconds) {
        throw new NotificationDeliveryUnavailableException();
    }

    @Override
    public void sendPasswordResetToken(VerificationChannel channel, String destination,
                                       String token, long expiresInSeconds) {
        throw new NotificationDeliveryUnavailableException();
    }

    @Override
    public void sendTemporaryPassword(String destination, String temporaryPassword) {
        throw new NotificationDeliveryUnavailableException();
    }
}
