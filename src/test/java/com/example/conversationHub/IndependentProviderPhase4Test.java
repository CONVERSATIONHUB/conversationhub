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
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.BookingService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
    @Autowired private PublicCatalogService catalogService;
    @Autowired private InstitutionService institutionService;
    @Autowired private VerificationDocumentStorageService documentStorageService;
    @Autowired private SeekerRegistrationService seekerRegistrationService;
    @Autowired private IdentityService identityService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private MockMvc mockMvc;

    @Test
    void adminRegistrationCreatesMinimalPendingAccountAndOnlyAggregateReadAccess() {
        String providerPhone = phone();
        var result = providerManagementService.registerIndependentProviderByAdmin(
                new AdminIndependentProviderRegistrationRequest("New Provider", providerPhone, email(),
                        com.example.conversationHub.domain.enums.LanguageCode.EN,
                        ServiceCategory.COUNSELLING_COMFORTING), ADMIN);
        Provider provider = providerRepository.findAll().stream()
                .filter(p -> p.getUser().getPhone().equals(providerPhone))
                .findFirst().orElseThrow();

        assertThat(result.temporaryPassword()).hasSizeGreaterThan(24);
        assertThat(provider.getUser().getPasswordHash()).isNotEqualTo(result.temporaryPassword());
        assertThat(provider.getUser().isMustChangePassword()).isTrue();
        assertThat(provider.getRegistrationSource()).isEqualTo(ProviderRegistrationSource.MAIN_ADMIN);
        assertThat(provider.getRegisteredBy().getPhone()).isEqualTo(ADMIN);
        assertThat(provider.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(provider.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.PENDING);
        assertThat(provider.isPublished()).isFalse();
        assertThat(provider.isActive()).isFalse();
        assertThat(provider.getIdentityDetails()).isNull();
        assertThat(provider.getQualifications()).isNull();
        assertThat(provider.getSpecialisation()).isNull();
        assertThat(provider.getLocation()).isNull();
        assertThatThrownBy(() -> providerManagementService.listIndependentProviders(ADMIN))
                .isInstanceOf(ForbiddenException.class);

        var aggregate = providerManagementService.independentProviderAggregates(ADMIN);
        assertThat(aggregate.totalProviders()).isEqualTo(1);
        assertThat(aggregate.registeredByCurrentAdmin()).isEqualTo(1);
        assertThat(aggregate.byVerificationStatus().get("PENDING")).isEqualTo(1);
        assertThat(String.valueOf(aggregate)).doesNotContain(providerPhone, "New Provider");
    }

    @Test
    void registrationRejectsInstitutionalCategoriesAndKeepsUnapprovedProvidersHidden() {
        ServiceEntity counselling = service(ServiceCategory.COUNSELLING_COMFORTING);
        ServiceEntity healthcare = service(ServiceCategory.HEALTHCARE);
        ServiceEntity institutional = service(ServiceCategory.INSTITUTIONAL);

        assertThatThrownBy(() -> registerIndependentProvider(
                counsellingCategoryRequest(phone(), institutional)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("independent providers");
        assertThatThrownBy(() -> registerIndependentProvider(
                counsellingCategoryRequest(phone(), healthcare)))
                .isInstanceOf(IllegalArgumentException.class);

        RegisterIndependentProviderRequest request = counsellingCategoryRequest(phone(), counselling);
        Long providerId = registerIndependentProvider(request);
        Provider provider = providerRepository.findById(providerId).orElseThrow();

        assertThat(provider.getInstitution()).isNull();
        assertThat(provider.getRegistrationSource()).isEqualTo(ProviderRegistrationSource.SELF_SERVICE);
        assertThat(provider.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(provider.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.PENDING);
        assertThat(provider.isPublished()).isFalse();
        assertThat(provider.isActive()).isFalse();
        assertThat(provider.getUser().getAccountType()).isEqualTo(AccountType.INDEPENDENT_PROVIDER);
        assertThat(provider.getUser().isVerified()).isFalse();

        assertThat(catalogService.listVerifiedProviders()).extracting("id").doesNotContain(providerId);
        assertThatThrownBy(() -> catalogService.getProviderDetail(providerId))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> providerManagementService.listPendingIndependentProviders(ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> providerManagementService.verificationDetail(providerId, ADMIN))
                .isInstanceOf(ForbiddenException.class);
        assertThat(providerManagementService.independentProviderAggregates(ADMIN).totalProviders()).isEqualTo(1);

        // Unapproved providers cannot publish services or accept appointments.
        String providerUsername = provider.getUser().getPhone();
        assertThatThrownBy(() -> offeringService.createOffering(providerUsername,
                counsellingOffering("Paid counselling", true, new BigDecimal("15000"))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> bookingService.requestBooking(registerVerifiedSeeker(),
                new CreateBookingRequest(providerId, 1L, null, false, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not available for bookings");

        assertThatThrownBy(() -> providerManagementService.verifyIndependentProvider(providerId, ADMIN, "Credentials checked"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(providerRepository.findById(providerId).orElseThrow().getVerificationStatus())
                .isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void mainAdminCannotRejectOrReadIndependentProviderVerification() {
        Long providerId = registerIndependentProvider(
                counsellingCategoryRequest(phone(), service(ServiceCategory.COUNSELLING_COMFORTING)));

        assertThatThrownBy(() -> providerManagementService.rejectIndependentProvider(providerId, ADMIN, "Unverified credentials"))
                .isInstanceOf(ForbiddenException.class);
        Provider rejected = providerRepository.findById(providerId).orElseThrow();
        assertThat(rejected.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(rejected.isPublished()).isFalse();
        assertThat(rejected.getUser().isVerified()).isFalse();
        assertThat(catalogService.listVerifiedProviders()).extracting("id").doesNotContain(providerId);
        assertThatThrownBy(() -> providerManagementService.providerDecisionHistory(providerId, ADMIN))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void verificationEvidenceIsOwnerAndPendingAdminReviewOnly() throws Exception {
        Long firstId = registerIndependentProvider(
                counsellingCategoryRequest(phone(), service(ServiceCategory.COUNSELLING_COMFORTING)));
        Long secondId = registerIndependentProvider(
                counsellingCategoryRequest(phone(), service(ServiceCategory.COUNSELLING_COMFORTING)));
        String first = providerRepository.findById(firstId).orElseThrow().getUser().getPhone();
        String second = providerRepository.findById(secondId).orElseThrow().getUser().getPhone();
        String admin = ADMIN;

        MockMultipartFile pdf = new MockMultipartFile("file", "certificate.pdf",
                "application/pdf", "%PDF-1.4\ncertificate content".getBytes(StandardCharsets.UTF_8));
        VerificationDocumentView uploaded = documentStorageService.uploadOwnDocument(first, pdf);
        assertThat(uploaded.originalFilename()).isEqualTo("certificate.pdf");
        assertThat(documentStorageService.listOwnDocuments(first)).hasSize(1);
        assertThat(documentStorageService.loadOwnDocument(first, uploaded.id()).resource().exists()).isTrue();

        assertThat(documentStorageService.listOwnDocuments(second)).isEmpty();
        assertThatThrownBy(() -> documentStorageService.loadOwnDocument(second, uploaded.id()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(documentStorageService.uploadOwnDocument(second, pdf).originalFilename())
                .isEqualTo("certificate.pdf");
        assertThatThrownBy(() -> documentStorageService.listDocumentsForAdminReview(firstId, second))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> documentStorageService.listDocumentsForAdminReview(firstId, admin))
                .isInstanceOf(ForbiddenException.class);

        mockMvc.perform(get("/api/providers/me/documents/" + uploaded.id())
                        .header("Authorization", basicAuth(first, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(pdf.getBytes()));
        mockMvc.perform(get("/api/providers/me/documents/" + uploaded.id())
                        .header("Authorization", basicAuth(second, PASSWORD)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/providers/" + firstId + "/documents")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin).roles("MAIN_ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/providers/" + firstId + "/documents/" + uploaded.id())
                        .with(SecurityMockMvcRequestPostProcessors.user(admin).roles("MAIN_ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/public/providers/" + firstId))
                .andExpect(status().isBadRequest());

        MockMultipartFile badType = new MockMultipartFile("file", "notes.txt",
                "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> documentStorageService.uploadOwnDocument(first, badType))
                .isInstanceOf(IllegalArgumentException.class);
        MockMultipartFile spoofed = new MockMultipartFile("file", "fake.pdf",
                "application/pdf", "not a pdf".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> documentStorageService.uploadOwnDocument(first, spoofed))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> documentStorageService.listDocumentsForAdminReview(firstId, ADMIN))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("confidential");
    }

    @Test
    void profileUpdatesArePendingReverificationAndPrivateFromAdminAndOtherProviders() {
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
        assertThat(pending.isPendingReverification()).isTrue();
        assertThat(pending.getBiography()).isNull();
        assertThat(pending.getPendingBiography()).isEqualTo("Public biography");
        assertThat(pending.getPendingIdentityDetails()).isEqualTo("Secret ID details");

        ProviderOwnProfileView own = providerProfileService.getOwnProfile(first);
        assertThat(own.id()).isEqualTo(firstId);
        assertThat(own.latestDecisionReason()).isEqualTo("Approved");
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
        assertThat(publicDetail.biography()).isNull();
        assertThat(String.valueOf(publicDetail)).doesNotContain("Secret ID details");

        // Rejection of a re-verification discards pending values and keeps approved state.
        providerProfileService.updateOwnProfile(second, new ProviderUpdateRequest(
                null, "Changed specialisation", null, null, null, null, null,
                null, null, null, null, null, null,
                "Changed biography", null, null, null, null, null));
        assertThatThrownBy(() -> providerManagementService.rejectIndependentProvider(secondId, ADMIN, "Evidence insufficient"))
                .isInstanceOf(ForbiddenException.class);
        Provider afterReject = providerRepository.findById(secondId).orElseThrow();
        assertThat(afterReject.isPendingReverification()).isTrue();
        assertThat(afterReject.getSpecialisation()).isNotEqualTo("Changed specialisation");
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
                        .header("Authorization", basicAuth(counselling, PASSWORD)))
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
                manager, new CreateInstitutionalProviderRequest("Doctor", phone(), email(),
                        PASSWORD, LanguageCode.EN, institutional.getId(), "General medicine",
                        ServiceMode.IN_PERSON, 48, "Cancel before the day.", "Dar es Salaam",
                        "National ID", "Medical degree", "doc-ref", 0, 24, "No-show rule", 24));
        providerManagementService.verifyInstitutionalProvider(institutionId, staffProviderId, manager);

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
        return providerManagementService.registerIndependentProvider(request);
    }

    private Long approveIndependent(RegisterIndependentProviderRequest request) {
        Long id = registerIndependentProvider(request);
        Provider provider = providerRepository.findById(id).orElseThrow();
        provider.setVerificationStatus(VerificationStatus.VERIFIED);
        provider.setLifecycleStatus(ProviderLifecycleStatus.ACTIVE);
        provider.setActive(true);
        provider.setPublished(true);
        provider.getUser().setVerified(true);
        providerRepository.save(provider);
        return id;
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
