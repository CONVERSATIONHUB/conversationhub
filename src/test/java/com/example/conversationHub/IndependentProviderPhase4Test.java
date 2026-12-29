package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.BookingStatus;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ProviderRegistrationSource;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.ProviderBlockedDateService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.ProviderOfferingService;
import com.example.conversationHub.service.ProviderProfileService;
import com.example.conversationHub.service.PublicCatalogService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.VerificationDocumentStorageService;
import com.example.conversationHub.web.dto.AdminProviderView;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.DecisionRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.ProviderBlockedDateRequest;
import com.example.conversationHub.web.dto.ProviderDecisionHistoryView;
import com.example.conversationHub.web.dto.ProviderDetailView;
import com.example.conversationHub.web.dto.ProviderOfferingRequest;
import com.example.conversationHub.web.dto.ProviderOwnProfileView;
import com.example.conversationHub.web.dto.ProviderStatsView;
import com.example.conversationHub.web.dto.ProviderUpdateRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.AdminIndependentProviderRegistrationRequest;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.SearchResultsView;
import com.example.conversationHub.web.dto.SlotRequest;
import com.example.conversationHub.web.dto.VerificationDetailView;
import com.example.conversationHub.web.dto.VerificationDocumentView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 4: Independent Provider Management workflows and security boundaries.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class IndependentProviderPhase4Test {

    private static final String ADMIN = "+255700000000";
    private static final String PASSWORD = "Pass12345!";
    private static int sequence;

    @Autowired private ProviderManagementService providerManagementService;
    @Autowired private ProviderProfileService providerProfileService;
    @Autowired private ProviderOfferingService offeringService;
    @Autowired private ProviderBlockedDateService blockedDateService;
    @Autowired private AvailabilityService availabilityService;
    @Autowired private BookingService bookingService;
    @Autowired private AccountService accountService;
    @Autowired private PublicCatalogService catalogService;
    @Autowired private InstitutionService institutionService;
    @Autowired private VerificationDocumentStorageService documentStorageService;
    @Autowired private SeekerRegistrationService seekerRegistrationService;
    @Autowired private IdentityService identityService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private MockMvc mockMvc;

    @Test
    void independentProviderRegistrationFormUsesResponsiveCategoryFreeCard() throws Exception {
        String html = mockMvc.perform(get("/dashboard/admin/providers/independent/new")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Create Independent Provider Account",
                "Create the provider's account. Their account becomes active immediately.",
                "name=\"name\"", "name=\"phone\"", "name=\"email\"", "name=\"languageCode\"",
                "md:grid-cols-2", "Create Provider Account", "Cancel")
                .doesNotContain("name=\"category\"", "SMS and email delivery are not integrated",
                        "temporary password");
    }

    @Test
    void providerPageShowsCredentialOnceAfterSuccessfulRegistration() throws Exception {
        String providerPhone = phone();
        var result = mockMvc.perform(post("/dashboard/admin/providers/independent/register")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())).with(csrf())
                        .param("name", "Flash Credential Provider")
                        .param("phone", providerPhone)
                        .param("email", email())
                        .param("languageCode", "EN"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();
        assertThat(result.getResponse().getRedirectedUrl())
                .isEqualTo("/dashboard/admin/providers/independent/registration-success");
        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        String html = mockMvc.perform(get("/dashboard/admin/providers/independent/registration-success")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())).session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Flash Credential Provider", providerPhone,
                "Copy credentials", "Copy password", "SMS and email delivery are not integrated");
        mockMvc.perform(get("/dashboard/admin/providers/independent/registration-success")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/dashboard/admin/providers/independent/new"));
    }

    @Test
    void mainAdminProviderRegistrationReturnsOneTimeCredentialOnlyOnCreate() throws Exception {
        String providerPhone = phone();
        String payload = "{\"name\":\"One Time Provider\",\"phone\":\"" + providerPhone
                + "\",\"email\":\"" + email() + "\",\"languageCode\":\"EN\"}";
        mockMvc.perform(post("/api/admin/providers").with(csrf())
                        .with(user(registerVerifiedSeeker()).roles(AccountType.SEEKER.name()))
                        .contentType("application/json").content(payload))
                .andExpect(status().isForbidden());

        String response = mockMvc.perform(post("/api/admin/providers").with(csrf())
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name()))
                        .contentType("application/json").content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).contains("One Time Provider", providerPhone, "temporaryPassword");
        String temporaryPassword = response.replaceAll(
                "(?s).*\\\"temporaryPassword\\\":\\\"([^\\\"]+)\\\".*", "$1");
        AppUser user = userRepository.findByPhone(providerPhone).orElseThrow();
        assertThat(temporaryPassword).isNotBlank();
        assertThat(notifications.temporaryPasswordIfRecorded(providerPhone)).isNull();
        assertThat(user.getPasswordHash()).doesNotContain(temporaryPassword);
        assertThat(user.isMustChangePassword()).isTrue();
        assertThat(passwordEncoder.matches(temporaryPassword, user.getPasswordHash())).isTrue();

        String laterResponse = mockMvc.perform(get("/api/admin/providers")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(laterResponse).doesNotContain(temporaryPassword, providerPhone, "One Time Provider");
    }

    @Test
    void adminRegistrationCreatesImmediatelyActiveAccountAndOnlyAggregateReadAccess() {
        String providerPhone = phone();
        var result = providerManagementService.registerIndependentProviderByAdmin(
                new AdminIndependentProviderRegistrationRequest("New Provider", providerPhone, email(),
                        com.example.conversationHub.domain.enums.LanguageCode.EN), ADMIN);
        Provider provider = providerRepository.findAll().stream()
                .filter(p -> p.getUser().getPhone().equals(providerPhone))
                .findFirst().orElseThrow();

        String temporaryPassword = result.temporaryPassword();
        assertThat(temporaryPassword).hasSizeGreaterThan(24);
        assertThat(result.toString()).doesNotContain(temporaryPassword).contains("[REDACTED]");
        assertThat(provider.getUser().getPasswordHash()).isNotEqualTo(temporaryPassword);
        assertThat(provider.getService()).isNull();
        assertThat(provider.getUser().isMustChangePassword()).isTrue();
        assertThat(provider.getRegistrationSource()).isEqualTo(ProviderRegistrationSource.MAIN_ADMIN);
        assertThat(provider.getRegisteredBy().getPhone()).isEqualTo(ADMIN);
        assertThat(provider.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(provider.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.ACTIVE);
        assertThat(provider.isPublished()).isTrue();
        assertThat(provider.isActive()).isTrue();
        assertThat(provider.getUser().isVerified()).isTrue();
        assertThat(provider.getIdentityDetails()).isNull();
        assertThat(provider.getQualifications()).isNull();
        assertThat(provider.getSpecialisation()).isNull();
        assertThat(provider.getLocation()).isNull();
        assertThatThrownBy(() -> providerManagementService.listIndependentProviders(ADMIN))
                .isInstanceOf(ForbiddenException.class);

        var aggregate = providerManagementService.independentProviderAggregates(ADMIN);
        assertThat(aggregate.totalProviders()).isEqualTo(1);
        assertThat(aggregate.registeredByCurrentAdmin()).isEqualTo(1);
        assertThat(aggregate.byLifecycleStatus().get("ACTIVE")).isEqualTo(1);
        assertThat(String.valueOf(aggregate)).doesNotContain(providerPhone, "New Provider");
    }

    @Test
    void mainAdminCanRegisterProviderWhenServiceCatalogueIsEmpty() {
        serviceRepository.deleteAll();
        serviceRepository.flush();
        assertThat(serviceRepository.count()).isZero();

        String providerPhone = phone();
        var result = providerManagementService.registerIndependentProviderByAdmin(
                new AdminIndependentProviderRegistrationRequest("Catalogue Free Provider", providerPhone,
                        null, LanguageCode.SW), ADMIN);
        Provider provider = providerRepository.findAll().stream()
                .filter(candidate -> candidate.getUser().getPhone().equals(providerPhone))
                .findFirst().orElseThrow();

        assertThat(provider.getService()).isNull();
        assertThat(provider.isActive()).isTrue();
        assertThat(provider.isPublished()).isTrue();
        assertThat(provider.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.ACTIVE);
        assertThat(provider.getUser().isMustChangePassword()).isTrue();
        assertThat(result.temporaryPassword()).isNotBlank();
        assertThat(result.toString()).doesNotContain(result.temporaryPassword());
    }

    @Test
    void registrationIsMainAdminOnlyAndProvidersAreOperationalImmediately() {
        ServiceEntity counselling = service(ServiceCategory.COUNSELLING_COMFORTING);
        ServiceEntity healthcare = service(ServiceCategory.HEALTHCARE);
        ServiceEntity institutional = service(ServiceCategory.INSTITUTIONAL);

        assertThatThrownBy(() -> providerManagementService.registerIndependentProvider(
                counsellingCategoryRequest(phone(), counselling)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.registerIndependentProviderByAdmin(
                new RegisterIndependentProviderRequest("Bad category", phone(), email(), PASSWORD,
                        com.example.conversationHub.domain.enums.LanguageCode.EN, institutional.getId(), "Role",
                        ServiceMode.REMOTE, 24, "Cancel", "Online", null, null, null,
                        0, 24, null, 24), ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("independent providers");
        assertThatThrownBy(() -> providerManagementService.registerIndependentProviderByAdmin(
                new RegisterIndependentProviderRequest("Bad category", phone(), email(), PASSWORD,
                        com.example.conversationHub.domain.enums.LanguageCode.EN, healthcare.getId(), "Role",
                        ServiceMode.REMOTE, 24, "Cancel", "Online", null, null, null,
                        0, 24, null, 24), ADMIN))
                .isInstanceOf(IllegalArgumentException.class);

        RegisterIndependentProviderRequest request = counsellingCategoryRequest(phone(), counselling);
        Long providerId = registerIndependentProvider(request);
        Provider provider = providerRepository.findById(providerId).orElseThrow();

        assertThat(provider.getInstitution()).isNull();
        assertThat(provider.getRegistrationSource()).isEqualTo(ProviderRegistrationSource.MAIN_ADMIN);
        assertThat(provider.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(provider.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.ACTIVE);
        assertThat(provider.isPublished()).isTrue();
        assertThat(provider.isActive()).isTrue();
        assertThat(provider.getUser().getAccountType()).isEqualTo(AccountType.INDEPENDENT_PROVIDER);
        assertThat(provider.getUser().isVerified()).isTrue();

        assertThat(catalogService.listVerifiedProviders()).extracting("id").contains(providerId);
        assertThat(catalogService.getProviderDetail(providerId).id()).isEqualTo(providerId);
        assertThatThrownBy(() -> providerManagementService.listPendingIndependentProviders(ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.verificationDetail(providerId, ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThat(providerManagementService.independentProviderAggregates(ADMIN).totalProviders()).isEqualTo(1);

        // Active providers can immediately publish services.
        String providerUsername = provider.getUser().getPhone();
        assertThat(offeringService.createOffering(providerUsername,
                counsellingOffering("Paid counselling", true, new BigDecimal("15000"))).active()).isTrue();

        assertThatThrownBy(() -> providerManagementService.verifyIndependentProvider(providerId, ADMIN, "Credentials checked"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(providerRepository.findById(providerId).orElseThrow().getLifecycleStatus())
                .isEqualTo(ProviderLifecycleStatus.ACTIVE);
    }

    @Test
    void mainAdminCannotRejectOrReadIndependentProviderVerification() {
        Long providerId = registerIndependentProvider(
                counsellingCategoryRequest(phone(), service(ServiceCategory.COUNSELLING_COMFORTING)));

        assertThatThrownBy(() -> providerManagementService.rejectIndependentProvider(providerId, ADMIN, "Unverified credentials"))
                .isInstanceOf(ForbiddenException.class);
        Provider rejected = providerRepository.findById(providerId).orElseThrow();
        assertThat(rejected.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(rejected.isPublished()).isTrue();
        assertThat(rejected.getUser().isVerified()).isTrue();
        assertThat(catalogService.listVerifiedProviders()).extracting("id").contains(providerId);
        assertThatThrownBy(() -> providerManagementService.providerDecisionHistory(providerId, ADMIN))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void qualificationDocumentEndpointsAreRemovedForProvidersAndMainAdmin() throws Exception {
        Long firstId = registerIndependentProvider(
                counsellingCategoryRequest(phone(), service(ServiceCategory.COUNSELLING_COMFORTING)));
        String first = providerRepository.findById(firstId).orElseThrow().getUser().getPhone();
        mockMvc.perform(get("/api/providers/me/documents")
                        .with(SecurityMockMvcRequestPostProcessors.user(first)
                                .roles("INDEPENDENT_PROVIDER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/providers/" + firstId + "/documents")
                        .with(SecurityMockMvcRequestPostProcessors.user(ADMIN).roles("MAIN_ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/providers/" + firstId + "/documents/1")
                        .with(SecurityMockMvcRequestPostProcessors.user(ADMIN).roles("MAIN_ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileUpdatesTakeEffectImmediatelyAndRemainPrivateFromAdminAndOtherProviders() {
        ServiceEntity counselling = service(ServiceCategory.COUNSELLING_COMFORTING);
        Long firstId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        Long secondId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        String first = providerRepository.findById(firstId).orElseThrow().getUser().getPhone();
        String second = providerRepository.findById(secondId).orElseThrow().getUser().getPhone();

        providerProfileService.updateOwnProfile(first, new ProviderUpdateRequest(
                null, "Trauma support", "Secret ID details", null, null, null, null,
                null, null, null, null, null, null,
                "Public biography", "Certified counsellor", 8, "English, Swahili",
                "Supportive counselling", null));
        Provider pending = providerRepository.findById(firstId).orElseThrow();
        assertThat(pending.isPendingReverification()).isFalse();
        assertThat(pending.getBiography()).isEqualTo("Public biography");
        assertThat(pending.getPendingBiography()).isNull();
        assertThat(pending.getIdentityDetails()).isEqualTo("Secret ID details");

        ProviderOwnProfileView own = providerProfileService.getOwnProfile(first);
        assertThat(own.id()).isEqualTo(firstId);
        ProviderStatsView stats = providerProfileService.getOwnStats(first);
        assertThat(stats.totalBookings()).isZero();
        assertThatThrownBy(() -> providerProfileService.getOwnProfile(ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.verificationDetail(firstId, second))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> providerManagementService.listIndependentProviders(ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.verificationDetail(firstId, ADMIN))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> providerManagementService.verifyIndependentProvider(firstId, ADMIN, "Re-verified"))
                .isInstanceOf(ForbiddenException.class);
        ProviderDetailView publicDetail = catalogService.getProviderDetail(firstId);
        assertThat(publicDetail.biography()).isEqualTo("Public biography");
        assertThat(String.valueOf(publicDetail)).doesNotContain("Secret ID details");

        // Provider profile edits are immediate and do not enter a review queue.
        providerProfileService.updateOwnProfile(second, new ProviderUpdateRequest(
                null, "Changed specialisation", null, null, null, null, null,
                null, null, null, null, null, null,
                "Changed biography", null, null, null, null, null));
        assertThatThrownBy(() -> providerManagementService.rejectIndependentProvider(secondId, ADMIN, "Evidence insufficient"))
                .isInstanceOf(ForbiddenException.class);
        Provider afterReject = providerRepository.findById(secondId).orElseThrow();
        assertThat(afterReject.isPendingReverification()).isFalse();
        assertThat(afterReject.getSpecialisation()).isEqualTo("Changed specialisation");
        assertThat(afterReject.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void offeringsEnforceOwnershipApprovalAndPastoralFreeServiceRules() {
        Long firstId = approveIndependent(counsellingCategoryRequest(phone(),
                service(ServiceCategory.COUNSELLING_COMFORTING)));
        Long secondId = approveIndependent(counsellingCategoryRequest(phone(),
                service(ServiceCategory.PASTORAL)));
        String first = providerRepository.findById(firstId).orElseThrow().getUser().getPhone();
        String second = providerRepository.findById(secondId).orElseThrow().getUser().getPhone();

        var paid = offeringService.createOffering(first,
                counsellingOffering("Individual counselling", false, new BigDecimal("20000")));
        assertThat(paid.price()).isEqualByComparingTo("20000");
        assertThat(paid.currency()).isEqualTo("TZS");
        assertThat(paid.freeService()).isFalse();
        assertThat(paid.active()).isTrue();

        assertThatThrownBy(() -> offeringService.createOffering(first,
                new ProviderOfferingRequest("Health check", null, ServiceCategory.HEALTHCARE,
                        30, BigDecimal.ZERO, "TZS", true, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("counselling or pastoral");
        assertThatThrownBy(() -> offeringService.createOffering(first,
                new ProviderOfferingRequest("Free counselling", null,
                        ServiceCategory.COUNSELLING_COMFORTING, 30, null, "TZS", false, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("price greater than zero");
        assertThatThrownBy(() -> offeringService.createOffering(second,
                new ProviderOfferingRequest("Paid pastoral", null, ServiceCategory.PASTORAL,
                        30, new BigDecimal("5000"), "TZS", false, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be free");
        assertThatThrownBy(() -> offeringService.createOffering(second,
                new ProviderOfferingRequest("Pastoral care", null, ServiceCategory.PASTORAL,
                        30, new BigDecimal("100"), "TZS", true, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be free");
        var freePastoral = offeringService.createOffering(second,
                new ProviderOfferingRequest("Pastoral care", null, ServiceCategory.PASTORAL,
                        45, null, "TZS", true, true));
        assertThat(freePastoral.price()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(freePastoral.freeService()).isTrue();

        assertThatThrownBy(() -> offeringService.updateOffering(second, paid.id(),
                counsellingOffering("Hijacked", true, BigDecimal.ZERO)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> offeringService.setOfferingActive(second, paid.id(), false))
                .isInstanceOf(ForbiddenException.class);
        assertThat(offeringService.listOwnOfferings(second)).extracting("id")
                .containsExactly(freePastoral.id());

        offeringService.setOfferingActive(first, paid.id(), false);
        assertThat(catalogService.getProviderDetail(firstId).offerings()).isEmpty();
        assertThat(catalogService.listVerifiedProviders(
                com.example.conversationHub.web.dto.ProviderFilter.empty(), "paid"))
                .extracting("id").doesNotContain(firstId);
    }

    @Test
    void schedulesAndUnavailableDatesAreProviderScopedAndPreventOverlaps() {
        ServiceEntity counselling = service(ServiceCategory.COUNSELLING_COMFORTING);
        Long firstId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        Long secondId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        String first = providerRepository.findById(firstId).orElseThrow().getUser().getPhone();
        String second = providerRepository.findById(secondId).orElseThrow().getUser().getPhone();

        LocalDateTime start = LocalDateTime.now().plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0);
        Long slotId = availabilityService.createSlot(firstId, first,
                new SlotRequest(start, start.plusMinutes(30), 1, false));
        assertThat(slotRepository.findById(slotId).orElseThrow().getProvider().getId()).isEqualTo(firstId);

        assertThatThrownBy(() -> availabilityService.listProviderSlots(firstId, second))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> availabilityService.createSlot(firstId, second,
                new SlotRequest(start.plusMinutes(60), start.plusMinutes(90), 1, false)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> availabilityService.createSlot(firstId, ADMIN,
                new SlotRequest(start.plusMinutes(60), start.plusMinutes(90), 1, false)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> availabilityService.createSlot(firstId, first,
                new SlotRequest(start.plusMinutes(15), start.plusMinutes(45), 1, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlap");

        var blocked = blockedDateService.add(firstId, first,
                new ProviderBlockedDateRequest(start.toLocalDate(), "Personal day"));
        assertThat(blockedDateService.list(firstId, first)).hasSize(1);
        assertThatThrownBy(() -> blockedDateService.list(secondId, first))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> blockedDateService.remove(firstId, blocked.id(), second))
                .isInstanceOf(ForbiddenException.class);
        assertThat(catalogService.listAvailableSlots(firstId)).isEmpty();
        assertThat(availabilityService.listProviderSlots(firstId, first)).hasSize(1);
    }

    @Test
    void appointmentDecisionsAreScopedHistoryIsKeptAndMainAdminIsBlocked() {
        ServiceEntity counselling = service(ServiceCategory.COUNSELLING_COMFORTING);
        Long firstId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        Long secondId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        String first = providerRepository.findById(firstId).orElseThrow().getUser().getPhone();
        String second = providerRepository.findById(secondId).orElseThrow().getUser().getPhone();
        String seeker = registerVerifiedSeeker();

        LocalDateTime start = LocalDateTime.now().plusDays(3).withHour(11).withMinute(0).withSecond(0).withNano(0);
        Long slotId = availabilityService.createSlot(firstId, first,
                new SlotRequest(start, start.plusMinutes(30), 1, false));
        Long bookingId = bookingService.requestBooking(seeker,
                new CreateBookingRequest(firstId, slotId, "Need support", false, null, null));

        assertThatThrownBy(() -> bookingService.getBooking(bookingId, second))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> bookingService.approve(bookingId, second, new DecisionRequest("Hijack")))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> bookingService.approve(bookingId, ADMIN, new DecisionRequest("Admin")))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> bookingService.institutionBookings(ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThat(bookingService.providerBookings(second)).isEmpty();
        assertThat(bookingService.getBooking(bookingId, first).id()).isEqualTo(bookingId);

        // An unavailable date added after the request blocks confirmation.
        blockedDateService.add(firstId, first,
                new ProviderBlockedDateRequest(start.toLocalDate(), "Unavailable"));
        assertThatThrownBy(() -> bookingService.approve(bookingId, first, new DecisionRequest("Approve")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unavailable");
        assertThat(bookingRepository.findById(bookingId).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PENDING);
        blockedDateService.remove(firstId,
                blockedDateService.list(firstId, first).get(0).id(), first);

        bookingService.approve(bookingId, first, new DecisionRequest("Accepted"));
        assertThat(bookingRepository.findById(bookingId).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
        assertThatThrownBy(() -> bookingService.approve(bookingId, first, new DecisionRequest("Again")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not pending");
        bookingService.cancelByStaff(bookingId, first,
                new com.example.conversationHub.web.dto.CancelRequest("Schedule change"));
        assertThat(bookingRepository.findById(bookingId).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CANCELLED);
        assertThat(bookingRepository.findById(bookingId).orElseThrow().getDecisionReason())
                .isEqualTo("Schedule change");
    }

    @Test
    void publicDiscoveryIsAnonymousPrivacySafeAndRequiresAuthForBookings() throws Exception {
        Long counsellingId = approveIndependent(counsellingCategoryRequest(phone(),
                service(ServiceCategory.COUNSELLING_COMFORTING)));
        Long pastoralId = approveIndependent(counsellingCategoryRequest(phone(),
                service(ServiceCategory.PASTORAL)));
        String counselling = providerRepository.findById(counsellingId).orElseThrow().getUser().getPhone();
        String pastoral = providerRepository.findById(pastoralId).orElseThrow().getUser().getPhone();
        offeringService.createOffering(counselling,
                counsellingOffering("Paid session", false, new BigDecimal("12000")));
        offeringService.createOffering(pastoral,
                new ProviderOfferingRequest("Pastoral visit", null, ServiceCategory.PASTORAL,
                        30, null, "TZS", true, true));

        mockMvc.perform(get("/api/public/providers")).andExpect(status().isOk());
        mockMvc.perform(get("/api/public/services")).andExpect(status().isOk());
        mockMvc.perform(get("/api/public/providers?pricing=free"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Pastoral")));
        assertThat(catalogService.listVerifiedProviders(
                com.example.conversationHub.web.dto.ProviderFilter.empty(), "free"))
                .extracting("id").contains(pastoralId);
        assertThat(catalogService.listVerifiedProviders(
                com.example.conversationHub.web.dto.ProviderFilter.empty(), "paid"))
                .extracting("id").contains(counsellingId);

        SearchResultsView search = catalogService.search("", ServiceCategory.PASTORAL,
                null, "", "Pastoral", null, null, null, null, "free", "name");
        assertThat(search.providers()).extracting("id").contains(pastoralId)
                .doesNotContain(counsellingId);
        assertThat(catalogService.listVerifiedProviders().stream()
                .map(String::valueOf).toList().toString())
                .doesNotContain("National ID").doesNotContain("Diploma in counselling");

        mockMvc.perform(get("/api/bookings/mine")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/providers/me")
                        .with(SecurityMockMvcRequestPostProcessors.user(counselling)
                                .roles("INDEPENDENT_PROVIDER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/providers/me")
                        .with(SecurityMockMvcRequestPostProcessors.user(ADMIN).roles("MAIN_ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void phase3InstitutionProviderSeparationRemainsIntact() {
        ServiceEntity counselling = service(ServiceCategory.COUNSELLING_COMFORTING);
        ServiceEntity institutional = service(ServiceCategory.INSTITUTIONAL);
        Long independentId = approveIndependent(counsellingCategoryRequest(phone(), counselling));
        String independent = providerRepository.findById(independentId).orElseThrow().getUser().getPhone();

        String manager = phone();
        Long institutionId = institutionService.registerInstitution(
                new RegisterInstitutionRequest(new InstitutionRequest("Clinic",
                        com.example.conversationHub.domain.enums.InstitutionType.HEALTHCARE,
                        "Ilala", "Tanzania", "Dar es Salaam", phone(), email(), "Address",
                        java.util.Set.of(ServiceCategory.HEALTHCARE)),
                        "Manager", manager, email(), LanguageCode.EN), ADMIN);
        Long staffProviderId = providerManagementService.createInstitutionalProvider(institutionId,
                manager, new CreateInstitutionalProviderRequest("Doctor", institutional.getId(), "General medicine",
                        ServiceMode.IN_PERSON, 48, "Cancel before the day.", "Dar es Salaam",
                        0, 24, "No-show rule", 24));

        assertThat(providerRepository.findById(independentId).orElseThrow().getInstitution()).isNull();
        assertThat(providerRepository.findById(staffProviderId).orElseThrow().getInstitution().getId())
                .isEqualTo(institutionId);
        assertThatThrownBy(() -> availabilityService.listProviderSlots(staffProviderId, independent))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> offeringService.createOffering(manager,
                counsellingOffering("Institutional counselling", true, BigDecimal.ZERO)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.verificationDetail(staffProviderId, ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.providerDecisionHistory(staffProviderId, ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThat(catalogService.listVerifiedProviders().stream()
                .map(com.example.conversationHub.web.dto.ProviderView::id))
                .contains(independentId)
                .doesNotContain(staffProviderId);
        assertThat(catalogService.listVerifiedProviders(new com.example.conversationHub.web.dto.ProviderFilter(
                null, institutionId.toString(), null, null, null)).stream()
                .map(com.example.conversationHub.web.dto.ProviderView::id))
                .contains(staffProviderId)
                .doesNotContain(independentId);
    }

    /* ---------- helpers ---------- */

    private Long registerIndependentProvider(RegisterIndependentProviderRequest request) {
        Long providerId = providerManagementService.registerIndependentProviderByAdmin(request, ADMIN);
        accountService.completeRequiredPasswordChange(request.phone(), request.password());
        return providerId;
    }

    private Long approveIndependent(RegisterIndependentProviderRequest request) {
        return registerIndependentProvider(request);
    }

    private ServiceEntity service(ServiceCategory category) {
        return serviceRepository.findByActiveTrue().stream()
                .filter(s -> s.getCategory() == category)
                .findFirst()
                .orElseGet(() -> {
                    ServiceEntity created = new ServiceEntity();
                    created.setCategory(category);
                    created.setServiceType(switch (category) {
                        case PASTORAL -> "Pastoral care";
                        case HEALTHCARE -> "Healthcare consultation";
                        case COUNSELLING_COMFORTING -> "Counselling";
                        case INSTITUTIONAL -> "Institutional appointment";
                    });
                    created.setDurationMinutes(30);
                    created.setActive(true);
                    return serviceRepository.save(created);
                });
    }

    private RegisterIndependentProviderRequest counsellingCategoryRequest(String providerPhone,
                                                                          ServiceEntity service) {
        return new RegisterIndependentProviderRequest("Provider " + providerPhone, providerPhone,
                email(), PASSWORD, LanguageCode.EN, service.getId(), "Emotional support",
                ServiceMode.REMOTE, 48, "Cancel before the day.", "Online",
                "National ID 12345", "Diploma in counselling", "ref-" + providerPhone,
                0, 24, "No-show rule", 24);
    }

    private ProviderOfferingRequest counsellingOffering(String name, boolean free, BigDecimal price) {
        return new ProviderOfferingRequest(name, "Support session",
                ServiceCategory.COUNSELLING_COMFORTING, 45, price, "TZS", free, true);
    }

    private String registerVerifiedSeeker() {
        String phone = phone();
        AuthRegistrationResponse registration = seekerRegistrationService.registerWithVerification(
                new RegisterSeekerRequest("Seeker", phone, email(), PASSWORD, LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        return phone;
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 2000000 + ++sequence);
    }

    private static String email() {
        return "phase4-" + ++sequence + "@example.test";
    }

    private static String basicAuth(String username, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }
}
