package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.PasswordResetToken;
import com.example.conversationHub.domain.VerificationChallenge;
import com.example.conversationHub.domain.enums.VerificationChallengeType;
import com.example.conversationHub.domain.enums.VerificationChannel;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.PasswordResetTokenRepository;
import com.example.conversationHub.repository.VerificationChallengeRepository;
import com.example.conversationHub.web.dto.AuthChallengeResponse;
import com.example.conversationHub.web.dto.ContactChangeRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

/**
 * Verification and password recovery. Delivery is delegated to a configured identity
 * notification provider; the application fails closed when no provider is available.
 */
@Service
@Transactional
public class IdentityService {

    private static final Logger log = LoggerFactory.getLogger(IdentityService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final VerificationChallengeRepository challengeRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;
    private final IdentityNotificationService notificationService;
    private final AuthenticationRateLimiter rateLimiter;
    private final SessionRegistry sessionRegistry;
    private final MessageSource messageSource;
    private final long codeTtlMinutes;
    private final long resetTtlMinutes;
    private final int maxAttempts;

    public IdentityService(VerificationChallengeRepository challengeRepository,
                           PasswordResetTokenRepository tokenRepository,
                           AppUserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           AuditService auditService,
                           CurrentUserService currentUserService,
                           IdentityNotificationService notificationService,
                           AuthenticationRateLimiter rateLimiter,
                           SessionRegistry sessionRegistry,
                           MessageSource messageSource,
                           @Value("${app.verification.code-ttl-minutes:30}") long codeTtlMinutes,
                           @Value("${app.password-reset.ttl-minutes:30}") long resetTtlMinutes,
                           @Value("${app.verification.max-attempts:5}") int maxAttempts) {
        this.challengeRepository = challengeRepository;
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.notificationService = notificationService;
        this.rateLimiter = rateLimiter;
        this.sessionRegistry = sessionRegistry;
        this.messageSource = messageSource;
        this.codeTtlMinutes = codeTtlMinutes;
        this.resetTtlMinutes = resetTtlMinutes;
        this.maxAttempts = maxAttempts;
    }

    public AuthChallengeResponse createChallenge(AppUser user, VerificationChannel channel,
                                                 VerificationChallengeType type, String targetValue) {
        requireDelivery(channel);
        rateLimiter.consume("verification:" + type.name() + ":" + channel.name(), targetValue);
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        VerificationChallenge challenge = new VerificationChallenge();
        challenge.setUser(user);
        challenge.setChannel(channel);
        challenge.setType(type);
        challenge.setTargetValue(targetValue);
        challenge.setCodeHash(passwordEncoder.encode(code));
        challenge.setExpiresAt(LocalDateTime.now().plusMinutes(codeTtlMinutes));
        challenge.setAttempts(0);
        VerificationChallenge saved = challengeRepository.save(challenge);
        notificationService.sendVerificationCode(saved.getId(), channel, targetValue, code,
                Duration.ofMinutes(codeTtlMinutes).toSeconds());
        return new AuthChallengeResponse(saved.getId(), channel.name(), targetValue, user.getId());
    }

    /** Verifies a registration or contact-change challenge and returns the verified user. */
    @Transactional(noRollbackFor = InvalidIdentityTokenException.class)
    public AppUser verifyChallenge(Long challengeId, String code) {
        rateLimiter.consumeSensitiveSource("verification-attempt");
        VerificationChallenge challenge = challengeRepository.findById(challengeId)
                .orElseThrow(() -> new InvalidIdentityTokenException(message("auth.invalid_code")));
        if (challenge.getType() != VerificationChallengeType.REGISTRATION) {
            throw new InvalidIdentityTokenException(message("auth.invalid_code"));
        }
        AppUser user = challenge.getUser();
        validateChallenge(challenge, code);

        challenge.setConsumedAt(LocalDateTime.now());
        challengeRepository.save(challenge);
        if (!user.isVerified()) {
            user.setVerified(true);
            userRepository.save(user);
            auditService.record(user, "USER_VERIFIED", "APP_USER", user.getId());
        }
        return user;
    }

    /** Convenience alias used by controllers and other services. */
    public AppUser verify(Long challengeId, String code) {
        return verifyChallenge(challengeId, code);
    }

    /** Invalidates the previous challenge and issues a fresh one for the same purpose. */
    public AuthChallengeResponse resendCode(Long challengeId) {
        VerificationChallenge previous = challengeRepository.findById(challengeId)
                .orElseThrow(() -> new InvalidIdentityTokenException(message("auth.invalid_code")));
        if (previous.getAttempts() >= maxAttempts || previous.getConsumedAt() != null
                || !previous.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new InvalidIdentityTokenException(message("auth.code_expired"));
        }
        previous.setConsumedAt(LocalDateTime.now());
        challengeRepository.save(previous);
        return createChallenge(previous.getUser(), previous.getChannel(), previous.getType(),
                previous.getTargetValue());
    }

    public AuthChallengeResponse resend(Long challengeId) {
        return resendCode(challengeId);
    }

    /** Issues a reset token only through the user's verified phone; callers always get the same response. */
    public void forgotPassword(String identifier) {
        rateLimiter.consume("password-reset", identifier);
        requireDelivery(VerificationChannel.PHONE);
        if (identifier == null || identifier.isBlank()) {
            return;
        }
        String trimmed = identifier.trim();
        Optional<AppUser> found = userRepository.findByPhone(trimmed)
                .or(() -> userRepository.findByEmail(trimmed));
        if (found.isEmpty()) return;

        AppUser user = found.get();
        if (!user.isVerified() || !user.isActive() || user.getPhone() == null || user.getPhone().isBlank()) return;

        String reference = UUID.randomUUID().toString();
        String rawToken = randomToken();
        LocalDateTime now = LocalDateTime.now();
        invalidateOutstandingResetTokens(user.getId(), now);
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(user);
        token.setReference(reference);
        token.setTokenHash(passwordEncoder.encode(rawToken));
        token.setExpiresAt(now.plusMinutes(resetTtlMinutes));
        token.setAttempts(0);
        PasswordResetToken saved = tokenRepository.save(token);
        try {
            notificationService.sendPasswordResetToken(VerificationChannel.PHONE, user.getPhone(),
                    reference + ":" + rawToken, Duration.ofMinutes(resetTtlMinutes).toSeconds());
        } catch (IdentityNotificationException ex) {
            saved.setConsumedAt(LocalDateTime.now());
            tokenRepository.save(saved);
            log.error("Password-reset delivery failed; response remains generic ({})",
                    ex.getClass().getSimpleName());
        }
    }

    public void requestPasswordReset(String identifier) {
        forgotPassword(identifier);
    }

    /** Consumes a recovery token and stores the new (hashed) password. */
    @Transactional(noRollbackFor = InvalidIdentityTokenException.class)
    public AppUser resetPassword(String tokenValue, String newPassword) {
        rateLimiter.consumeSensitiveSource("password-reset-attempt");
        PasswordPolicy.validate(newPassword);
        if (tokenValue == null || !tokenValue.contains(":")) {
            throw new InvalidIdentityTokenException(message("auth.invalid_token"));
        }
        int separator = tokenValue.indexOf(':');
        String reference = tokenValue.substring(0, separator);
        String rawToken = tokenValue.substring(separator + 1);
        PasswordResetToken token = tokenRepository.findByReference(reference)
                .orElseThrow(() -> new InvalidIdentityTokenException(message("auth.invalid_token")));
        if (token.getConsumedAt() != null) {
            throw new InvalidIdentityTokenException(message("auth.invalid_token"));
        }
        if (!token.getExpiresAt().isAfter(LocalDateTime.now())
                || token.getAttempts() >= maxAttempts) {
            throw new InvalidIdentityTokenException(message("auth.invalid_token"));
        }
        if (!passwordEncoder.matches(rawToken, token.getTokenHash())) {
            token.setAttempts(token.getAttempts() + 1);
            tokenRepository.save(token);
            throw new InvalidIdentityTokenException(message("auth.invalid_token"));
        }

        AppUser user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        invalidateOutstandingResetTokens(user.getId(), LocalDateTime.now());
        expireSessions(user);
        auditService.record(user, "PASSWORD_RESET", "APP_USER", user.getId());
        return user;
    }

    /** Starts a contact change and delivers the code through the selected verified channel. */
    public AuthChallengeResponse requestContactChange(String username, ContactChangeRequest request) {
        return requestContactChange(username, request.phone(), request.email());
    }

    public AuthChallengeResponse requestContactChange(String username, String phone, String email) {
        AppUser user = currentUserService.require(username);
        String newPhone = normalize(phone);
        String newEmail = normalize(email);

        VerificationChannel channel;
        String targetValue;
        if (newPhone != null && !newPhone.equals(normalize(user.getPhone()))) {
            assertPhoneAvailable(newPhone, user);
            channel = VerificationChannel.PHONE;
            targetValue = newPhone;
        } else if (newEmail != null && !newEmail.equalsIgnoreCase(normalize(user.getEmail()))) {
            assertEmailAvailable(newEmail, user);
            channel = VerificationChannel.EMAIL;
            targetValue = newEmail;
        } else {
            throw new IllegalArgumentException("No new contact value was supplied");
        }
        return createChallenge(user, channel, VerificationChallengeType.CONTACT_CHANGE, targetValue);
    }

    /** Applies a verified contact change after repeating the uniqueness checks. */
    @Transactional(noRollbackFor = InvalidIdentityTokenException.class)
    public AppUser verifyContactChange(String username, Long challengeId, String code) {
        rateLimiter.consumeSensitiveSource("contact-verification-attempt");
        AppUser user = currentUserService.require(username);
        VerificationChallenge challenge = challengeRepository.findById(challengeId)
                .orElseThrow(() -> new InvalidIdentityTokenException(message("auth.invalid_code")));
        if (challenge.getType() != VerificationChallengeType.CONTACT_CHANGE
                || challenge.getUser() == null || !challenge.getUser().getId().equals(user.getId())) {
            throw new InvalidIdentityTokenException(message("auth.invalid_code"));
        }
        validateChallenge(challenge, code);

        String targetValue = challenge.getTargetValue();
        if (challenge.getChannel() == VerificationChannel.PHONE) {
            assertPhoneAvailable(targetValue, user);
            user.setPhone(targetValue);
        } else {
            assertEmailAvailable(targetValue, user);
            user.setEmail(targetValue);
        }
        userRepository.save(user);
        challenge.setConsumedAt(LocalDateTime.now());
        challengeRepository.save(challenge);
        auditService.record(user, "CONTACT_UPDATED", "APP_USER", user.getId());
        return user;
    }

    @Transactional(readOnly = true)
    public Optional<VerificationChallenge> findChallenge(Long challengeId) {
        return challengeRepository.findById(challengeId);
    }

    private void validateChallenge(VerificationChallenge challenge, String code) {
        if (code == null || code.isBlank()) {
            throw new InvalidIdentityTokenException(message("auth.invalid_code"));
        }
        if (challenge.getConsumedAt() != null) {
            throw new InvalidIdentityTokenException(message("auth.invalid_code"));
        }
        if (!challenge.getExpiresAt().isAfter(LocalDateTime.now())
                || challenge.getAttempts() >= maxAttempts) {
            throw new InvalidIdentityTokenException(message("auth.code_expired"));
        }
        if (!passwordEncoder.matches(code.trim(), challenge.getCodeHash())) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            challengeRepository.save(challenge);
            throw new InvalidIdentityTokenException(message("auth.invalid_code"));
        }
    }

    private void requireDelivery(VerificationChannel channel) {
        if (!notificationService.isConfiguredFor(channel)) {
            throw new NotificationDeliveryUnavailableException();
        }
    }

    private void invalidateOutstandingResetTokens(Long userId, LocalDateTime consumedAt) {
        tokenRepository.findByUser_IdAndConsumedAtIsNull(userId).forEach(token -> {
            token.setConsumedAt(consumedAt);
            tokenRepository.save(token);
        });
    }

    private void expireSessions(AppUser user) {
        Set<String> usernames = user.getEmail() == null || user.getEmail().isBlank()
                ? Set.of(user.getPhone())
                : Set.of(user.getPhone(), user.getEmail());
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof UserDetails details && usernames.contains(details.getUsername())) {
                for (SessionInformation session : sessionRegistry.getAllSessions(principal, false)) {
                    session.expireNow();
                }
            }
        }
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void assertPhoneAvailable(String phone, AppUser user) {
        userRepository.findByPhone(phone).ifPresent(existing -> {
            if (!existing.getId().equals(user.getId())) {
                throw new IllegalArgumentException("Phone number is already registered");
            }
        });
    }

    private void assertEmailAvailable(String email, AppUser user) {
        userRepository.findByEmail(email).ifPresent(existing -> {
            if (!existing.getId().equals(user.getId())) {
                throw new IllegalArgumentException("Email address is already registered");
            }
        });
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}
