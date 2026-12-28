package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AppRole;
import com.example.conversationHub.domain.PasswordResetToken;
import com.example.conversationHub.domain.VerificationChallenge;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.AppRoleRepository;
import com.example.conversationHub.repository.PasswordResetTokenRepository;
import com.example.conversationHub.repository.VerificationChallengeRepository;
import com.example.conversationHub.security.UserDetailsServiceImpl;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.AuthenticationRateLimiter;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.UserAdminService;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class AuthenticationSecurityWorkflowTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private IdentityService identityService;
    @Autowired private AuthenticationRateLimiter authenticationRateLimiter;
    @Autowired private SeekerRegistrationService registrationService;
    @Autowired private AppUserRepository userRepository;
    @Autowired private AppRoleRepository roleRepository;
    @Autowired private AccountService accountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private VerificationChallengeRepository challengeRepository;
    @Autowired private PasswordResetTokenRepository resetTokenRepository;
    @Autowired private UserAdminService userAdminService;
    @Autowired private UserDetailsServiceImpl userDetailsService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;

    @Test
    void forgotPasswordIsGenericAndNeverReturnsResetToken() throws Exception {
        String registeredPhone = registerVerifiedSeeker();

        String existingResponse = forgotPasswordResponse(registeredPhone);
        String unknownResponse = forgotPasswordResponse(phone());

        assertThat(existingResponse).isEqualTo(unknownResponse);
        assertThat(existingResponse).doesNotContain("token", "resetToken", notifications.resetToken(registeredPhone));
    }

    @Test
    void passwordResetRejectsWeakExpiredAndReusedTokens() {
        String weakPasswordPhone = registerVerifiedSeeker();
        identityService.forgotPassword(weakPasswordPhone);
        String weakPasswordToken = notifications.resetToken(weakPasswordPhone);
        assertThatThrownBy(() -> identityService.resetPassword(weakPasswordToken, "short"))
                .isInstanceOf(IllegalArgumentException.class);
        identityService.resetPassword(weakPasswordToken, "StrongerPass123!");
        assertThatThrownBy(() -> identityService.resetPassword(weakPasswordToken, "AnotherPass123!"))
                .isInstanceOf(IllegalArgumentException.class);

        String expiredPhone = registerVerifiedSeeker();
        identityService.forgotPassword(expiredPhone);
        String expiredToken = notifications.resetToken(expiredPhone);
        String reference = expiredToken.substring(0, expiredToken.indexOf(':'));
        PasswordResetToken stored = resetTokenRepository.findByReference(reference).orElseThrow();
        stored.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        resetTokenRepository.save(stored);
        assertThatThrownBy(() -> identityService.resetPassword(expiredToken, "StrongerPass123!"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void browserAndApiRegistrationRequireOutOfBandVerification() throws Exception {
        String browserPhone = phone();
        mockMvc.perform(post("/register/seeker")
                        .with(csrf())
                        .param("name", "Browser Seeker")
                        .param("phone", browserPhone)
                        .param("email", email())
                        .param("password", "StrongPass123!")
                        .param("languageCode", "EN")
                        .param("consentGiven", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrlPattern("/verify?challengeId=*"));

        AppUser browserUser = userRepository.findByPhone(browserPhone).orElseThrow();
        assertThat(browserUser.isVerified()).isFalse();
        VerificationChallenge browserChallenge = challengeRepository
                .findByUserIdOrderByCreatedAtDesc(browserUser.getId()).get(0);
        assertThat(userDetailsService.loadUserByUsername(browserPhone).isEnabled()).isFalse();

        mockMvc.perform(post("/verify")
                        .with(csrf())
                        .param("challengeId", browserChallenge.getId().toString())
                        .param("code", notifications.verificationCode(browserChallenge.getId())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        assertThat(userRepository.findById(browserUser.getId()).orElseThrow().isVerified()).isTrue();

        String apiPhone = phone();
        MvcResult apiRegistration = mockMvc.perform(post("/api/auth/register/seeker")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"API Seeker\",\"phone\":\"" + apiPhone
                                + "\",\"email\":\"" + email()
                                + "\",\"password\":\"StrongPass123!\",\"languageCode\":\"EN\","
                                + "\"consentGiven\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        AppUser apiUser = userRepository.findByPhone(apiPhone).orElseThrow();
        VerificationChallenge apiChallenge = challengeRepository
                .findByUserIdOrderByCreatedAtDesc(apiUser.getId()).get(0);
        String apiResponse = apiRegistration.getResponse().getContentAsString();
        assertThat(apiResponse).doesNotContain("\"code\"",
                notifications.verificationCode(apiChallenge.getId()));
        assertThat(apiUser.isVerified()).isFalse();
    }

    @Test
    void expiredVerificationCodesAreRejectedAndFailedAttemptsPersist() {
        AuthRegistrationResponse registration = registrationService.registerWithVerification(
                new RegisterSeekerRequest("Unverified", phone(), email(), "StrongPass123!",
                        LanguageCode.EN, true));
        VerificationChallenge challenge = challengeRepository.findById(registration.challengeId()).orElseThrow();
        String wrongCode = notifications.verificationCode(challenge.getId()).equals("000000")
                ? "111111" : "000000";
        assertThatThrownBy(() -> identityService.verifyChallenge(challenge.getId(), wrongCode))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(challengeRepository.findById(challenge.getId()).orElseThrow().getAttempts()).isEqualTo(1);

        challenge.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        challengeRepository.save(challenge);
        assertThatThrownBy(() -> identityService.verifyChallenge(challenge.getId(),
                notifications.verificationCode(challenge.getId())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void csrfProtectsStateChangingApiRequestsAndUnverifiedUsersRemainBlocked() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType("application/json")
                        .content("{\"phone\":\"+255700123456\"}"))
                .andExpect(status().isForbidden());

        String unverifiedPhone = phone();
        registrationService.registerWithVerification(
                new RegisterSeekerRequest("Unverified", unverifiedPhone, email(), "StrongPass123!",
                        LanguageCode.EN, true));
        mockMvc.perform(get("/api/me")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic(unverifiedPhone, "StrongPass123!")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void formLoginLogoutAndCsrfRemainEnabled() throws Exception {
        String phone = registerVerifiedSeeker();
        MockHttpSession beforeLogin = new MockHttpSession();

        MvcResult login = mockMvc.perform(post("/login")
                        .session(beforeLogin)
                        .with(csrf())
                        .param("username", phone)
                        .param("password", "StrongPass123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(authenticatedSession).isNotNull();

        mockMvc.perform(get("/dashboard").session(authenticatedSession))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/me/language")
                        .session(authenticatedSession)
                        .contentType("application/json")
                        .content("{\"languageCode\":\"SW\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/me/language")
                        .session(authenticatedSession)
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"languageCode\":\"SW\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/logout").session(authenticatedSession).with(csrf())
                        .accept(org.springframework.http.MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void resettingPasswordExpiresExistingSessions() throws Exception {
        String phone = registerVerifiedSeeker();
        MvcResult login = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", phone)
                        .param("password", "StrongPass123!"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);

        identityService.forgotPassword(phone);
        identityService.resetPassword(notifications.resetToken(phone), "ChangedPass123!");

        mockMvc.perform(get("/api/me").session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().string(org.hamcrest.Matchers.containsString("session has been expired")));
    }

    @Test
    void platformRoleComesFromAccountTypeAndUsersCannotSelfAssignAdmin() throws Exception {
        String seekerPhone = registerVerifiedSeeker();
        AppUser seeker = userRepository.findByPhone(seekerPhone).orElseThrow();

        assertThatThrownBy(() -> userAdminService.assignRole(seeker.getId(), AccountType.MAIN_ADMIN,
                "MAIN_ADMIN", seekerPhone))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> userAdminService.assignRole(seeker.getId(), AccountType.SEEKER,
                "SEEKER", ADMIN))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("cannot manage individual account roles");
        mockMvc.perform(post("/api/admin/users/" + seeker.getId() + "/role")
                        .with(csrf())
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic(seekerPhone, "StrongPass123!"))
                        .contentType("application/json")
                        .content("{\"accountType\":\"MAIN_ADMIN\",\"roleName\":\"MAIN_ADMIN\"}"))
                .andExpect(status().isForbidden());

        assertThatThrownBy(() -> userAdminService.assignRole(
                seeker.getId(), AccountType.INDEPENDENT_PROVIDER, null, ADMIN))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("cannot manage individual account roles");
        AppUser reassigned = userRepository.findById(seeker.getId()).orElseThrow();
        assertThat(reassigned.getAccountType()).isEqualTo(AccountType.SEEKER);
        assertThat(reassigned.getRole().getName()).isEqualTo(AccountType.SEEKER.name());

        UserDetails adminDetails = userDetailsService.loadUserByUsername(ADMIN);
        assertThat(adminDetails.getAuthorities()).extracting("authority").containsExactly("ROLE_MAIN_ADMIN");
    }

    @Test
    void institutionalProviderAccountsCannotBeCreatedOrAuthenticate() throws Exception {
        assertThatThrownBy(() -> accountService.createUser("Legacy Provider", phone(), email(),
                "StrongPass123!", AccountType.INSTITUTIONAL_PROVIDER, "INSTITUTIONAL_PROVIDER",
                LanguageCode.EN, null, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("institution-managed records");

        AppRole legacyRole = roleRepository.findByName("INSTITUTIONAL_PROVIDER").orElseGet(() -> {
            AppRole role = new AppRole();
            role.setName("INSTITUTIONAL_PROVIDER");
            role.setDescription("Historical role retained for legacy references");
            return roleRepository.save(role);
        });
        String legacyPhone = phone();
        AppUser legacy = new AppUser();
        legacy.setName("Legacy Provider");
        legacy.setPhone(legacyPhone);
        legacy.setEmail(email());
        legacy.setPasswordHash(passwordEncoder.encode("StrongPass123!"));
        legacy.setVerified(true);
        legacy.setActive(true);
        legacy.setConsentGiven(true);
        legacy.setAccountType(AccountType.INSTITUTIONAL_PROVIDER);
        legacy.setRole(legacyRole);
        userRepository.save(legacy);

        assertThat(userDetailsService.loadUserByUsername(legacyPhone).isEnabled()).isFalse();
        mockMvc.perform(get("/dashboard")
                        .with(SecurityMockMvcRequestPostProcessors.user(legacyPhone)
                                .roles("INSTITUTIONAL_PROVIDER")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fixedWindowRateLimitRejectsExcessRequests() {
        String subject = "member-" + SEQUENCE.incrementAndGet() + "@example.test";
        String source = "workflow-test-" + SEQUENCE.incrementAndGet();
        authenticationRateLimiter.consume("password-reset", subject, source);
        authenticationRateLimiter.consume("password-reset", subject, source);
        authenticationRateLimiter.consume("password-reset", subject, source);
        assertThatThrownBy(() -> authenticationRateLimiter.consume("password-reset", subject, source))
                .isInstanceOf(com.example.conversationHub.service.RateLimitExceededException.class);
    }

    private String forgotPasswordResponse(String phone) throws Exception {
        return mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String registerVerifiedSeeker() {
        String phone = phone();
        AuthRegistrationResponse registration = registrationService.registerWithVerification(
                new RegisterSeekerRequest("Verified Seeker", phone, email(), "StrongPass123!",
                        LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        return phone;
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 3_000_000 + SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "identity" + SEQUENCE.incrementAndGet() + "@example.test";
    }
}
