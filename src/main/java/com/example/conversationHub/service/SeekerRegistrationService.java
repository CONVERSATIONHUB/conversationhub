package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.VerificationChallengeType;
import com.example.conversationHub.domain.enums.VerificationChannel;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.web.dto.AuthChallengeResponse;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class SeekerRegistrationService {

    private final AccountService accountService;
    private final IdentityService identityService;
    private final AppUserRepository userRepository;
    private final com.example.conversationHub.config.IdentityVerificationProperties verificationProperties;

    public SeekerRegistrationService(AccountService accountService,
                                     IdentityService identityService,
                                     AppUserRepository userRepository,
                                     com.example.conversationHub.config.IdentityVerificationProperties verificationProperties) {
        this.accountService = accountService;
        this.identityService = identityService;
        this.userRepository = userRepository;
        this.verificationProperties = verificationProperties;
    }

    /** Creates the same account for both the browser and API flows. */
    @Transactional
    public AuthRegistrationResponse registerSeeker(RegisterSeekerRequest request) {
        return registerWithVerification(request);
    }

    /**
     * Creates a seeker account. When external identity verification is enabled, dispatches
     * a phone verification challenge. When disabled, completes registration without OTP
     * delivery and without marking contact ownership as verified.
     */
    @Transactional
    public AuthRegistrationResponse registerWithVerification(RegisterSeekerRequest request) {
        AppUser user = accountService.createUser(
                request.name(),
                request.phone(),
                request.email(),
                request.password(),
                AccountType.SEEKER,
                "SEEKER",
                request.languageCode(),
                null,
                false
        );

        user.setConsentGiven(request.consentGiven());
        if (request.consentGiven()) {
            user.setConsentAt(LocalDateTime.now());
        }

        user.setVerified(false);
        if (verificationProperties.isEnabled()) {
            userRepository.save(user);

            AuthChallengeResponse challenge = identityService.createChallenge(
                    user, VerificationChannel.PHONE, VerificationChallengeType.REGISTRATION, user.getPhone());
            return new AuthRegistrationResponse(user.getId(), challenge.challengeId(),
                    challenge.channel());
        }

        // Verification disabled by platform configuration: account is usable now.
        // Do not falsely mark phone/email ownership as verified.
        userRepository.save(user);
        return new AuthRegistrationResponse(user.getId(), null, null);
    }
}
