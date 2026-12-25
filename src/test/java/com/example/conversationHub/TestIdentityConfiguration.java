package com.example.conversationHub;

import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.IdentityNotificationService;
import com.example.conversationHub.domain.enums.VerificationChannel;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.Order;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@TestConfiguration
public class TestIdentityConfiguration {

    @Bean
    @Primary
    RecordingIdentityNotificationService recordingIdentityNotificationService() {
        return new RecordingIdentityNotificationService();
    }

    @Bean
    @Order(1)
    CommandLineRunner createTestAdministrator(AppUserRepository userRepository,
                                              AccountService accountService) {
        return args -> {
            String phone = "+255700000000";
            if (userRepository.findByPhone(phone).isEmpty()) {
                accountService.createUser("Test Administrator", phone, "test-admin@example.test",
                        UUID.randomUUID().toString(), AccountType.MAIN_ADMIN, "MAIN_ADMIN",
                        LanguageCode.EN, null, true);
            }
        };
    }

    public static final class RecordingIdentityNotificationService implements IdentityNotificationService {

        private final ConcurrentMap<Long, String> verificationCodes = new ConcurrentHashMap<>();
        private final ConcurrentMap<String, String> resetTokens = new ConcurrentHashMap<>();
        private final ConcurrentMap<String, String> temporaryPasswords = new ConcurrentHashMap<>();

        @Override
        public boolean isConfiguredFor(VerificationChannel channel) {
            return true;
        }

        @Override
        public void sendVerificationCode(Long challengeId, VerificationChannel channel, String destination,
                                         String code, long expiresInSeconds) {
            verificationCodes.put(challengeId, code);
        }

        @Override
        public void sendPasswordResetToken(VerificationChannel channel, String destination, String token,
                                           long expiresInSeconds) {
            resetTokens.put(destination, token);
        }

        @Override
        public void sendTemporaryPassword(String destination, String temporaryPassword) {
            temporaryPasswords.put(destination, temporaryPassword);
        }

        public String verificationCode(Long challengeId) {
            String code = verificationCodes.get(challengeId);
            if (code == null) {
                throw new IllegalStateException("No test verification code was recorded");
            }
            return code;
        }

        public String resetToken(String destination) {
            String token = resetTokens.get(destination);
            if (token == null) {
                throw new IllegalStateException("No test reset token was recorded");
            }
            return token;
        }

        public String temporaryPassword(String destination) {
            String password = temporaryPasswords.get(destination);
            if (password == null) {
                throw new IllegalStateException("No test temporary password was recorded");
            }
            return password;
        }

        public String temporaryPasswordIfRecorded(String destination) {
            return temporaryPasswords.get(destination);
        }
    }
}
