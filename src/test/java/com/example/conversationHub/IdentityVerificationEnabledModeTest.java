package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.VerificationChallenge;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.VerificationChallengeType;
import com.example.conversationHub.domain.enums.VerificationChannel;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.VerificationChallengeRepository;
import com.example.conversationHub.security.UserDetailsServiceImpl;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.web.dto.AuthChallengeResponse;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class IdentityVerificationEnabledModeTest {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired private SeekerRegistrationService registrationService;
    @Autowired private IdentityService identityService;
    @Autowired private UserDetailsServiceImpl userDetailsService;
    @Autowired private AccountService accountService;
    @Autowired private AppUserRepository userRepository;
    @Autowired private VerificationChallengeRepository challengeRepository;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;

    @Test
    void registrationRequiresOtpBeforeLoginAndSupportsResendExpiryAndAttemptLimits() {
        String phone = phone();
        AuthRegistrationResponse registration = registrationService.registerWithVerification(
                new RegisterSeekerRequest("Enabled Seeker", phone, email(),
                        "StrongPass123!", LanguageCode.EN, true));
        AppUser user = userRepository.findByPhone(phone).orElseThrow();
        assertThat(user.isVerified()).isFalse();
        assertThat(userDetailsService.loadUserByUsername(phone).isEnabled()).isFalse();
        assertThat(registration.challengeId()).isNotNull();

        AuthChallengeResponse resent = identityService.resendCode(registration.challengeId());
        String code = notifications.verificationCode(resent.challengeId());
        String wrongCode = code.equals("000000") ? "111111" : "000000";
        assertThatThrownBy(() -> identityService.verifyChallenge(resent.challengeId(), wrongCode))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(challengeRepository.findById(resent.challengeId()).orElseThrow().getAttempts()).isEqualTo(1);

        VerificationChallenge expired = challengeRepository.findById(resent.challengeId()).orElseThrow();
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        challengeRepository.save(expired);
        assertThatThrownBy(() -> identityService.verifyChallenge(resent.challengeId(), code))
                .isInstanceOf(IllegalArgumentException.class);

        AuthChallengeResponse fresh = identityService.createChallenge(
                user, VerificationChannel.PHONE, VerificationChallengeType.REGISTRATION, phone);
        identityService.verifyChallenge(fresh.challengeId(),
                notifications.verificationCode(fresh.challengeId()));
        assertThat(userRepository.findById(user.getId()).orElseThrow().isVerified()).isTrue();
        assertThat(userDetailsService.loadUserByUsername(phone).isEnabled()).isTrue();
    }

    @Test
    void passwordRecoveryDeliversThroughConfiguredAdapterWhenEnabled() {
        String phone = phone();
        AuthRegistrationResponse registration = registrationService.registerWithVerification(
                new RegisterSeekerRequest("Recovery Seeker", phone, email(),
                        "StrongPass123!", LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        identityService.forgotPassword(phone);
        assertThat(notifications.resetToken(phone)).contains(":");
    }

    private static String phone() {
        return "+2557" + String.format("%08d", SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "enabled" + SEQUENCE.incrementAndGet() + "@example.test";
    }
}
