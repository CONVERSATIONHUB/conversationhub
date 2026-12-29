package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.VerificationChannel;
import com.example.conversationHub.repository.AppRoleRepository;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionRoleRepository;
import com.example.conversationHub.repository.VerificationChallengeRepository;
import com.example.conversationHub.security.UserDetailsServiceImpl;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.IdentityNotificationService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.InstitutionAccessService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.StaffService;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.CreateStaffRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.identity.verification.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(IdentityVerificationDisabledModeTest.StrictDeliveryConfiguration.class)
@Transactional
class IdentityVerificationDisabledModeTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private SeekerRegistrationService registrationService;
    @Autowired private IdentityService identityService;
    @Autowired private UserDetailsServiceImpl userDetailsService;
    @Autowired private InstitutionService institutionService;
    @Autowired private StaffService staffService;
    @Autowired private InstitutionAccessService accessService;
    @Autowired private AccountService accountService;
    @Autowired private AppRoleRepository roleRepository;
    @Autowired private InstitutionRoleRepository institutionRoleRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private InstitutionRepository institutionRepository;
    @Autowired private VerificationChallengeRepository challengeRepository;
    @Autowired private MessageSource messageSource;
    @Autowired private StrictNotificationService strictNotifications;

    @BeforeEach
    void ensureAdmin() {
        if (userRepository.findByPhone(ADMIN).isEmpty()) {
            accountService.createUser("Test Administrator", ADMIN, "test-admin@example.test",
                    UUID.randomUUID().toString(), AccountType.MAIN_ADMIN, "MAIN_ADMIN",
                    LanguageCode.EN, null, true);
        }
    }

    @Test
    void seekerRegistrationAndLoginWorkWithoutOtpOrDelivery() throws Exception {
        String phone = phone();
        mockMvc.perform(post("/register/seeker")
                        .with(csrf())
                        .param("name", "Disabled Mode Seeker")
                        .param("phone", phone)
                        .param("email", email())
                        .param("password", "StrongPass123!")
                        .param("languageCode", "EN")
                        .param("consentGiven", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        AppUser seeker = userRepository.findByPhone(phone).orElseThrow();
        assertThat(seeker.isVerified()).isFalse();
        assertThat(seeker.getPasswordHash()).isNotEqualTo("StrongPass123!");
        assertThat(challengeRepository.findByUserIdOrderByCreatedAtDesc(seeker.getId())).isEmpty();
        assertThat(userDetailsService.loadUserByUsername(phone).isEnabled()).isTrue();
        assertThat(strictNotifications.calls()).isZero();

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", phone)
                        .param("password", "StrongPass123!"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/api/me")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic(phone, "StrongPass123!")))
                .andExpect(status().isOk());

        // Direct /verify access cannot reactivate codes while verification is disabled.
        mockMvc.perform(get("/verify?challengeId=1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void apiSeekerRegistrationReturnsNoChallengeAndUsesLocalizedSuccess() throws Exception {
        String phone = phone();
        String body = mockMvc.perform(post("/api/auth/register/seeker")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"API Seeker\",\"phone\":\"" + phone
                                + "\",\"email\":\"" + email()
                                + "\",\"password\":\"StrongPass123!\",\"languageCode\":\"SW\","
                                + "\"consentGiven\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("\"challengeId\":null")
                .contains(messageSource.getMessage("auth.register.success_unverified", null, Locale.ENGLISH));
        assertThat(challengeRepository.findByUserIdOrderByCreatedAtDesc(
                userRepository.findByPhone(phone).orElseThrow().getId())).isEmpty();
        assertThat(strictNotifications.calls()).isZero();
    }

    @Test
    void contactChangeAppliesWithoutOtpAndRemainsUnverified() throws Exception {
        String phone = phone();
        String newEmail = email();
        registrationService.registerSeeker(new RegisterSeekerRequest("Contact Seeker", phone,
                null, "StrongPass123!", LanguageCode.EN, true));
        mockMvc.perform(post("/api/me/contact")
                        .with(csrf())
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic(phone, "StrongPass123!"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + newEmail + "\"}"))
                .andExpect(status().isOk());

        AppUser updated = userRepository.findByPhone(phone).orElseThrow();
        assertThat(updated.getEmail()).isEqualTo(newEmail);
        assertThat(updated.isVerified()).isFalse();
        assertThat(challengeRepository.findByUserIdOrderByCreatedAtDesc(updated.getId())).isEmpty();
        assertThat(strictNotifications.calls()).isZero();
        assertThatThrownBy(() -> identityService.verifyContactChange(phone, 1L, "123456"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void passwordRecoveryAndVerificationEndpointsDoNotDeliverOrIssueTokens() throws Exception {
        String phone = phone();
        registrationService.registerSeeker(new RegisterSeekerRequest("Recovery Seeker", phone,
                email(), "StrongPass123!", LanguageCode.EN, true));
        String swahili = messageSource.getMessage("auth.password_reset_unavailable", null, new Locale("sw"));
        assertThat(swahili).contains("hakupatikani");

        String body = mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains(messageSource.getMessage(
                "auth.password_reset_unavailable", null, Locale.ENGLISH));
        assertThat(challengeRepository.findByUserIdOrderByCreatedAtDesc(
                userRepository.findByPhone(phone).orElseThrow().getId())).isEmpty();
        assertThat(strictNotifications.calls()).isZero();
    }

    @Test
    void staffOnboardingWorksWithoutExternalDeliveryButInternalAuthorizationRemainsEnforced() {
        String managerPhone = phone();
        InstitutionRequest details = new InstitutionRequest("Disabled Mode Institution",
                InstitutionType.GOVERNMENT, "Ilala", "Tanzania", "Dar es Salaam",
                phone(), email(), "Sample address", Set.of(ServiceCategory.INSTITUTIONAL));
        Long institutionId = institutionService.registerInstitution(
                new RegisterInstitutionRequest(details, "Primary Manager", managerPhone,
                        email(), LanguageCode.EN), ADMIN);

        var role = institutionRoleRepository
                .findByInstitution_IdAndSystemKey(institutionId, "OFFICER").orElseThrow();
        String staffPhone = phone();
        Long staffId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Unverified Staff", staffPhone, null,
                        LanguageCode.EN, role.getId()));
        // Internal manager verification is still required for institution authorization.
        assertThatThrownBy(() -> accessService.require(institutionId, staffPhone,
                InstitutionPermission.BOOKING_VIEW)).isInstanceOf(ForbiddenException.class);

        staffService.verify(institutionId, staffId, managerPhone);
        assertThat(accessService.hasPermission(institutionId,
                userRepository.findByPhone(staffPhone).orElseThrow(),
                InstitutionPermission.BOOKING_VIEW)).isTrue();
        assertThatThrownBy(() -> staffService.verify(institutionId, staffId, staffPhone))
                .isInstanceOf(ForbiddenException.class);
        assertThat(strictNotifications.calls()).isZero();
        assertThat(challengeRepository.findAll()).isEmpty();
    }

    @Test
    void mainAdminPrivacyAndLegacyInstitutionalProviderBlockRemainIntact() {
        String managerPhone = phone();
        String privateContact = phone();
        InstitutionRequest details = new InstitutionRequest("Privacy Institution",
                InstitutionType.HEALTHCARE, "Ilala", "Tanzania", "Dar es Salaam",
                privateContact, email(), "Private address", Set.of(ServiceCategory.INSTITUTIONAL));
        Long institutionId = institutionService.registerInstitution(
                new RegisterInstitutionRequest(details, "Private Manager", managerPhone,
                        email(), LanguageCode.EN), ADMIN);
        Institution institution = institutionRepository.findById(institutionId).orElseThrow();
        assertThat(institution.getContactPhone()).isEqualTo(privateContact);
        assertThat(accessService.hasPermission(institutionId, userRepository.findByPhone(ADMIN).orElseThrow(),
                InstitutionPermission.BOOKING_VIEW)).isFalse();
        assertThat(strictNotifications.calls()).isZero();
    }

    private static String phone() {
        return "+2557" + String.format("%08d", SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "verification" + SEQUENCE.incrementAndGet() + "@example.test";
    }

    @TestConfiguration
    static class StrictDeliveryConfiguration {

        @Bean
        @Primary
        StrictNotificationService strictNotificationService() {
            return new StrictNotificationService();
        }
    }

    static class StrictNotificationService implements IdentityNotificationService {
        private final AtomicInteger calls = new AtomicInteger();

        int calls() {
            return calls.get();
        }

        private void fail(String operation) {
            calls.incrementAndGet();
            throw new AssertionError("External identity delivery must not be attempted: " + operation);
        }

        @Override
        public boolean isConfiguredFor(VerificationChannel channel) {
            return true;
        }

        @Override
        public void sendVerificationCode(Long challengeId, VerificationChannel channel,
                                         String destination, String code, long expiresInSeconds) {
            fail("verification code");
        }

        @Override
        public void sendPasswordResetToken(VerificationChannel channel, String destination,
                                           String token, long expiresInSeconds) {
            fail("password reset token");
        }

        @Override
        public void sendTemporaryPassword(String destination, String temporaryPassword) {
            fail("temporary password");
        }
    }
}
