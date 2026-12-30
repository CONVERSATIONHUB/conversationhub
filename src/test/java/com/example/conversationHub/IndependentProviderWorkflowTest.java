package com.example.conversationHub;

import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.ProviderBlockedDateService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.ProviderOfferingService;
import com.example.conversationHub.service.ProviderProfileService;
import com.example.conversationHub.service.PublicCatalogService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.SlotRecurrenceService;
import com.example.conversationHub.service.VerificationDocumentStorageService;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.ProviderBlockedDateRequest;
import com.example.conversationHub.web.dto.ProviderDetailView;
import com.example.conversationHub.web.dto.ProviderFilter;
import com.example.conversationHub.web.dto.ProviderOfferingRequest;
import com.example.conversationHub.web.dto.ProviderOfferingView;
import com.example.conversationHub.web.dto.ProviderUpdateRequest;
import com.example.conversationHub.web.dto.RecurrenceRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.RescheduleRequestDto;
import com.example.conversationHub.web.dto.SlotRequest;
import com.example.conversationHub.web.dto.VerificationDocumentView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class IndependentProviderWorkflowTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static Path tempStorageDir;

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) throws Exception {
        tempStorageDir = Files.createTempDirectory("ch-phase4-docs-");
        registry.add("app.storage.verification-dir", () -> tempStorageDir.toString());
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private ProviderManagementService providerManagementService;
    @Autowired private AccountService accountService;
    @Autowired private ProviderProfileService providerProfileService;
    @Autowired private ProviderOfferingService offeringService;
    @Autowired private ProviderBlockedDateService blockedDateService;
    @Autowired private VerificationDocumentStorageService documentStorageService;
    @Autowired private AvailabilityService availabilityService;
    @Autowired private SlotRecurrenceService recurrenceService;
    @Autowired private BookingService bookingService;
    @Autowired private PublicCatalogService catalogService;
    @Autowired private SeekerRegistrationService seekerRegistrationService;
    @Autowired private IdentityService identityService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;

    @Autowired private com.example.conversationHub.security.UserDetailsServiceImpl userDetailsService;

    @Test
    void independentRegistrationIsAdminOnlyAndImmediatelyOperational() throws Exception {
        ServiceEntity healthcare = ensureService(ServiceCategory.HEALTHCARE, "General Checkup");
        assertThatThrownBy(() -> providerManagementService.registerIndependentProviderByAdmin(
                new RegisterIndependentProviderRequest("Dr. Solo", phone(), email(), "StrongPass123!",
                        LanguageCode.EN, healthcare.getId(), "GP", ServiceMode.IN_PERSON,
                        24, "Cancel early.", "Dar", "ID-1", "MD", null, 0, 24, null, 24), ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("independent");

        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        mockMvc.perform(post("/register/provider")
                        .with(csrf())
                        .param("name", "Pending Counsellor")
                        .param("serviceId", counselling.getId().toString())
                        .param("specialisation", "Grief support")
                        .param("serviceMode", "REMOTE")
                        .param("location", "Online")
                        .param("responseDeadlineHours", "24")
                        .param("cancellationRule", "Cancel 24h ahead."))
                .andExpect(status().isMethodNotAllowed());

        Long providerId = providerManagementService.registerIndependentProviderByAdmin(
                independentRequest(phone(), counselling.getId()), ADMIN);
        Provider active = providerRepository.findById(providerId).orElseThrow();
        assertThat(active.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.ACTIVE);
        assertThat(active.isActive()).isTrue();
        assertThat(active.isPublished()).isTrue();
        assertThat(catalogService.listVerifiedProviders()).extracting("id").contains(providerId);
    }

    @Test
    void mainAdminSuspensionBlocksOperationsAndReactivationPreservesHistory() {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        Long providerId = createAndVerifyIndependent(providerPhone, counselling.getId());
        LocalDate day = LocalDate.now().plusDays(2);
        Long firstSlot = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(day.atTime(10, 0), day.atTime(10, 30), 1, false));
        Long secondSlot = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(day.atTime(11, 0), day.atTime(11, 30), 1, false));
        String seekerPhone = registerVerifiedSeeker();
        Long bookingId = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, firstSlot, null, false, null, null));

        providerManagementService.changeIndependentProviderLifecycle(
                providerId, ProviderLifecycleStatus.SUSPENDED, "Platform terms", ADMIN);
        Provider suspended = providerRepository.findById(providerId).orElseThrow();
        assertThat(suspended.isActive()).isFalse();
        assertThat(suspended.isPublished()).isFalse();
        assertThat(suspended.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.SUSPENDED);
        assertThat(userDetailsService.loadUserByUsername(providerPhone).isEnabled()).isFalse();
        assertThat(catalogService.listVerifiedProviders()).extracting("id").doesNotContain(providerId);
        assertThatThrownBy(() -> availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(day.atTime(12, 0), day.atTime(12, 30), 1, false)))
                .isInstanceOf(com.example.conversationHub.web.exception.ForbiddenException.class);
        assertThatThrownBy(() -> bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, secondSlot, null, false, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not available");
        assertThat(bookingRepository.findById(bookingId)).isPresent();
        assertThat(providerRepository.findById(providerId)).isPresent();

        providerManagementService.changeIndependentProviderLifecycle(
                providerId, ProviderLifecycleStatus.ACTIVE, null, ADMIN);
        assertThat(providerManagementService.getOwnProviderProfile(providerPhone).active()).isTrue();
        assertThat(userDetailsService.loadUserByUsername(providerPhone).isEnabled()).isTrue();
        assertThat(catalogService.listVerifiedProviders()).extracting("id").contains(providerId);
        assertThat(bookingRepository.findById(bookingId)).isPresent();
    }

    @Test
    void offeringsEnforcePastoralFreePricingAndOwnership() {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        ServiceEntity pastoral = ensureService(ServiceCategory.PASTORAL, "Pastoral Care");
        ServiceEntity healthcare = ensureService(ServiceCategory.HEALTHCARE, "Clinic Visit");

        String providerOnePhone = phone();
        String providerTwoPhone = phone();
        Long providerOneId = createAndVerifyIndependent(providerOnePhone, counselling.getId());
        createAndVerifyIndependent(providerTwoPhone, counselling.getId());

        // Pastoral must be free
        assertThatThrownBy(() -> offeringService.createOffering(providerOnePhone,
                new ProviderOfferingRequest("Pastoral Paid", "Invalid", ServiceCategory.PASTORAL,
                        45, new BigDecimal("10000"), "TZS", false, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("free");

        // Independent provider cannot offer healthcare
        assertThatThrownBy(() -> offeringService.createOffering(providerOnePhone,
                new ProviderOfferingRequest("Clinic", "Invalid", ServiceCategory.HEALTHCARE,
                        30, new BigDecimal("20000"), "TZS", false, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("counselling or pastoral");

        // Paid counselling requires positive price
        assertThatThrownBy(() -> offeringService.createOffering(providerOnePhone,
                new ProviderOfferingRequest("Counselling Paid", "Invalid", ServiceCategory.COUNSELLING_COMFORTING,
                        60, BigDecimal.ZERO, "TZS", false, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("greater than zero");

        ProviderOfferingView paid = offeringService.createOffering(providerOnePhone,
                new ProviderOfferingRequest("Deep Counselling", "1-on-1", ServiceCategory.COUNSELLING_COMFORTING,
                        60, new BigDecimal("25000.00"), "TZS", false, true));
        ProviderOfferingView freePastoral = offeringService.createOffering(providerOnePhone,
                new ProviderOfferingRequest("Prayer Support", "Encouragement", ServiceCategory.PASTORAL,
                        45, BigDecimal.ZERO, "TZS", true, true));
        ProviderOfferingView inactive = offeringService.createOffering(providerOnePhone,
                new ProviderOfferingRequest("Hidden Session", "Inactive", ServiceCategory.COUNSELLING_COMFORTING,
                        30, new BigDecimal("15000.00"), "TZS", false, false));

        // Cross-provider modification forbidden
        assertThatThrownBy(() -> offeringService.updateOffering(providerTwoPhone, paid.id(),
                new ProviderOfferingRequest("Hijack", null, ServiceCategory.COUNSELLING_COMFORTING,
                        60, new BigDecimal("1000.00"), "TZS", false, true)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> offeringService.setOfferingActive(providerTwoPhone, paid.id(), false))
                .isInstanceOf(ForbiddenException.class);

        // Public detail exposes active offerings only (not inactive)
        ProviderDetailView detail = catalogService.getProviderDetail(providerOneId);
        assertThat(detail.offerings()).extracting(ProviderOfferingView::id)
                .containsExactlyInAnyOrder(paid.id(), freePastoral.id())
                .doesNotContain(inactive.id());

        // Pricing filter works
        assertThat(catalogService.listVerifiedProviders(ProviderFilter.empty(), "paid"))
                .anyMatch(p -> p.id().equals(providerOneId));
        assertThat(catalogService.listVerifiedProviders(ProviderFilter.empty(), "free"))
                .anyMatch(p -> p.id().equals(providerOneId));

        // Verify pastoral-only provider is discoverable as free, not paid
        String pastorPhone = phone();
        Long pastorId = createAndVerifyIndependent(pastorPhone, pastoral.getId());
        assertThat(catalogService.listVerifiedProviders(ProviderFilter.empty(), "free"))
                .anyMatch(p -> p.id().equals(pastorId));
        assertThat(catalogService.listVerifiedProviders(ProviderFilter.empty(), "paid"))
                .noneMatch(p -> p.id().equals(pastorId));
    }

    @Test
    void seekerCanBookAnActiveOfferingWhenProviderHasNoActiveCatalogueService() {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        Long providerId = createAndVerifyIndependent(providerPhone, counselling.getId());
        Provider provider = providerRepository.findById(providerId).orElseThrow();
        provider.setService(null);
        providerRepository.saveAndFlush(provider);

        ProviderOfferingView offering = offeringService.createOffering(providerPhone,
                new ProviderOfferingRequest("Individual counselling", "Private session",
                        ServiceCategory.COUNSELLING_COMFORTING, 45, BigDecimal.valueOf(25000),
                        "TZS", false, true));
        LocalDateTime start = LocalDate.now().plusDays(5).atTime(10, 0);
        Long slotId = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(start, start.plusMinutes(45), 1, false));
        String seekerPhone = registerVerifiedSeeker();

        Long bookingId = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, slotId, offering.id(), "", false, "", ""));
        var booking = bookingRepository.findById(bookingId).orElseThrow();
        assertThat(booking.getService()).isNull();
        assertThat(booking.getProviderOffering().getId()).isEqualTo(offering.id());
        assertThat(com.example.conversationHub.web.dto.BookingView.from(booking).serviceType())
                .isEqualTo("Individual counselling");
    }

    @Test
    void verificationDocumentStorageValidatesContentAndEnforcesAccessBoundaries() throws Exception {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        String otherPhone = phone();
        Long providerId = providerManagementService.registerIndependentProviderByAdmin(
                independentRequest(providerPhone, counselling.getId()), ADMIN);
        providerManagementService.registerIndependentProviderByAdmin(
                independentRequest(otherPhone, counselling.getId()), ADMIN);

        // Reject spoofed content (non-PDF magic bytes)
        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "not-a-pdf".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> documentStorageService.uploadOwnDocument(providerPhone, spoofed))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("match");

        // Reject disallowed extension
        MockMultipartFile badExt = new MockMultipartFile(
                "file", "script.sh", "text/plain", "#!/bin/sh".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> documentStorageService.uploadOwnDocument(providerPhone, badExt))
                .isInstanceOf(IllegalArgumentException.class);

        // Valid PDF succeeds and stores outside webroot
        byte[] pdfBytes = "%PDF-1.4\n%test\n".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile validPdf = new MockMultipartFile(
                "file", "license.pdf", "application/pdf", pdfBytes);
        VerificationDocumentView uploaded = documentStorageService.uploadOwnDocument(providerPhone, validPdf);
        assertThat(uploaded.originalFilename()).isEqualTo("license.pdf");

        // Cross-provider download forbidden
        assertThatThrownBy(() -> documentStorageService.loadOwnDocument(otherPhone, uploaded.id()))
                .isInstanceOf(IllegalArgumentException.class);

        // Qualification document endpoints are no longer part of the application.
        mockMvc.perform(get("/api/admin/providers/" + providerId + "/documents/" + uploaded.id())
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isNotFound());

        assertThatThrownBy(() -> documentStorageService.loadDocumentForAdminReview(
                providerId, uploaded.id(), ADMIN))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void publicProviderProfileShowsAvailableSlotTimes() throws Exception {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        Long providerId = createAndVerifyIndependent(providerPhone, counselling.getId());
        LocalDate day = LocalDate.now().plusDays(3);
        availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(day.atTime(10, 0), day.atTime(10, 30), 1, false));

        String publicHtml = mockMvc.perform(get("/provider/" + providerId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(publicHtml).contains("10:00", "10:30", "Request Appointment");
    }

    @Test
    void providerSlotsStayIndependentFromWeeklyRulesAndBlockedDates() {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        Long providerId = createAndVerifyIndependent(providerPhone, counselling.getId());
        LocalDate firstDay = LocalDate.now().plusDays(4);

        Long shortSlot = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(firstDay.atTime(9, 0), firstDay.atTime(9, 30), 2, false));
        Long longSlot = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(firstDay.atTime(10, 0), firstDay.atTime(11, 30), 4, false));
        Long nextDaySlot = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(firstDay.plusDays(1).atTime(14, 0), firstDay.plusDays(1).atTime(15, 0), 1, false));

        recurrenceService.createRecurrence(providerId, providerPhone,
                new RecurrenceRequest(firstDay.getDayOfWeek().getValue(), LocalTime.of(8, 0),
                        LocalTime.of(8, 45), 3, firstDay, firstDay.plusDays(14)));
        assertThat(recurrenceService.listRecurrences(providerId, providerPhone)).hasSize(1);
        var manualSlots = availabilityService.listProviderSlots(providerId, providerPhone);
        assertThat(manualSlots).extracting("id").contains(shortSlot, longSlot, nextDaySlot);
        assertThat(manualSlots).hasSize(6);
        assertThat(manualSlots).extracting("capacity").contains(2, 4, 1, 3, 3, 3);
        assertThat(manualSlots.stream().map(slot -> java.time.Duration.between(
                        slot.startTime(), slot.endTime()).toMinutes()))
                .contains(30L, 90L, 60L, 45L, 45L, 45L);

        blockedDateService.add(providerId, providerPhone,
                new ProviderBlockedDateRequest(firstDay, "Unavailable"));
        assertThat(availabilityService.listProviderSlots(providerId, providerPhone))
                .extracting("id").contains(shortSlot, longSlot, nextDaySlot);
    }

    @Test
    void recurringSchedulesMaterializeFutureWeeksAndTimeBlocksRespectBookings() {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        Long providerId = createAndVerifyIndependent(providerPhone, counselling.getId());
        LocalDate firstDay = LocalDate.now().plusWeeks(3);
        LocalDate secondDay = firstDay.plusWeeks(1);

        recurrenceService.createRecurrence(providerId, providerPhone,
                new RecurrenceRequest(firstDay.getDayOfWeek().getValue(), LocalTime.of(8, 30),
                        LocalTime.of(9, 0), 2, firstDay, secondDay));
        var generated = availabilityService.listProviderSlots(providerId, providerPhone);
        assertThat(generated).filteredOn(slot -> slot.startTime().toLocalDate().equals(firstDay)
                        || slot.startTime().toLocalDate().equals(secondDay))
                .hasSize(2)
                .allSatisfy(slot -> assertThat(slot.capacity()).isEqualTo(2));

        blockedDateService.add(providerId, providerPhone,
                new ProviderBlockedDateRequest(firstDay, LocalTime.of(10, 0), LocalTime.of(11, 0), "Break"));
        assertThatThrownBy(() -> availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(firstDay.atTime(10, 15), firstDay.atTime(10, 45), 1, false)))
                .isInstanceOf(IllegalArgumentException.class);
        availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(firstDay.atTime(11, 0), firstDay.atTime(11, 30), 1, false));

        Long generatedSlotId = generated.stream()
                .filter(slot -> slot.startTime().toLocalDate().equals(firstDay))
                .findFirst().orElseThrow().id();
        String seekerPhone = registerVerifiedSeeker();
        bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, generatedSlotId, null, false, null, null));
        assertThatThrownBy(() -> blockedDateService.add(providerId, providerPhone,
                new ProviderBlockedDateRequest(firstDay, LocalTime.of(8, 45), LocalTime.of(8, 55), "Conflicts")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("appointments");
    }

    @Test
    void blockedDatesAndIndependentReschedulesAndDashboardIsolationWork() throws Exception {
        ServiceEntity counselling = ensureService(ServiceCategory.COUNSELLING_COMFORTING, "Counselling");
        String providerPhone = phone();
        String otherProviderPhone = phone();
        Long providerId = createAndVerifyIndependent(providerPhone, counselling.getId());
        createAndVerifyIndependent(otherProviderPhone, counselling.getId());

        // Blocked date rejects direct slots and recurrence generation
        LocalDate unavailableDate = LocalDate.now().plusDays(5);
        blockedDateService.add(providerId, providerPhone,
                new ProviderBlockedDateRequest(unavailableDate, "Personal leave"));
        assertThatThrownBy(() -> blockedDateService.add(providerId, otherProviderPhone,
                new ProviderBlockedDateRequest(unavailableDate.plusDays(1), "Cross access")))
                .isInstanceOf(ForbiddenException.class);

        LocalDateTime blockedStart = unavailableDate.atTime(10, 0);
        assertThatThrownBy(() -> availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(blockedStart, blockedStart.plusMinutes(30), 1, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blocked date or time");

        recurrenceService.createRecurrence(providerId, providerPhone,
                new RecurrenceRequest(unavailableDate.getDayOfWeek().getValue(),
                        LocalTime.of(9, 0), LocalTime.of(9, 30), 1,
                        unavailableDate, unavailableDate));
        assertThat(recurrenceService.generateSlots(
                providerId, providerPhone, unavailableDate, unavailableDate)).isEmpty();

        // Reschedule requests are visible to the owning independent provider only
        LocalDateTime slotOneTime = LocalDate.now().plusDays(2).atTime(11, 0);
        LocalDateTime slotTwoTime = LocalDate.now().plusDays(3).atTime(11, 0);
        Long slotOne = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(slotOneTime, slotOneTime.plusMinutes(30), 1, false));
        Long slotTwo = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(slotTwoTime, slotTwoTime.plusMinutes(30), 1, false));
        String seekerPhone = registerVerifiedSeeker();
        Long bookingId = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, slotOne, "Need session", false, null, null));
        bookingService.approve(bookingId, providerPhone, null);
        Long rescheduleId = bookingService.requestReschedule(bookingId, seekerPhone,
                RescheduleRequestDto.request(slotTwo, "Move to next day"));

        assertThat(bookingService.pendingReschedules(providerPhone))
                .extracting(RescheduleRequestDto::id)
                .containsExactly(rescheduleId);
        assertThat(bookingService.pendingReschedules(otherProviderPhone)).isEmpty();
        assertThatThrownBy(() -> bookingService.pendingReschedules(ADMIN))
                .isInstanceOf(ForbiddenException.class);

        // Profile update holds verified fields for re-verification and validates timezone
        assertThatThrownBy(() -> providerProfileService.updateOwnProfile(providerPhone,
                new ProviderUpdateRequest(null, null, null, null, null, null, null,
                        null, null, null, null, null, null,
                        null, null, null, null, null, "Not/A_Zone")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timezone");

        providerProfileService.updateOwnProfile(providerPhone,
                new ProviderUpdateRequest(null, null, null, null, null, null, null,
                        null, null, null, null, null, null,
                        "Experienced counsellor biography", "Licensed CBT", 7,
                        "English, Swahili", "Safe supportive sessions", "Africa/Dar_es_Salaam"));
        Provider pendingEdit = providerRepository.findById(providerId).orElseThrow();
        assertThat(pendingEdit.getTimezone()).isEqualTo("Africa/Dar_es_Salaam");
        assertThat(pendingEdit.isPendingReverification()).isFalse();
        assertThat(pendingEdit.getBiography()).isEqualTo("Experienced counsellor biography");
        assertThat(providerRepository.findById(providerId).orElseThrow().getBiography())
                .isEqualTo("Experienced counsellor biography");

        // Dedicated provider dashboard renders for owning provider, redirects non-providers
        mockMvc.perform(get("/dashboard/provider")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk());
        String providerAppointments = mockMvc.perform(get("/dashboard/provider/appointments")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerAppointments).contains("providerBookingsTitle")
                .doesNotContain("providerOfferingsTitle", "providerScheduleTitle", "providerProfileTitle");

        String providerNotifications = mockMvc.perform(get("/dashboard/notifications")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerNotifications).contains("providerNotificationsContent", "workspace-notifications",
                        "Mark all as read")
                .doesNotContain("provider-account-page", "providerBookingsTitle");
        String providerAccount = mockMvc.perform(get("/dashboard/account")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerAccount).contains("providerAccountContent", "providerAccountForm", providerPhone,
                        "provider-account.js", "Save changes", "Experienced counsellor biography")
                .doesNotContain("providerBookingsTitle");

        String providerServices = mockMvc.perform(get("/dashboard/provider/services")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerServices).contains("providerOfferingsTitle")
                .doesNotContain("providerBookingsTitle", "providerScheduleTitle", "providerProfileTitle");
        String providerSlotCreate = mockMvc.perform(get("/dashboard/provider/availability/create")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerSlotCreate).contains("providerSlotForm", "providerSlotsList")
                .doesNotContain("providerRecurrenceForm", "providerBlockedDateForm");
        String providerSlots = mockMvc.perform(get("/dashboard/provider/availability/slots")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerSlots).contains("providerSlotsList", "providerSlotForm")
                .doesNotContain("providerRecurrenceForm", "providerBlockedDateForm");
        String providerWeekly = mockMvc.perform(get("/dashboard/provider/availability/weekly")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerWeekly).contains("providerRecurrenceForm", "providerRecurrencesList")
                .doesNotContain("providerSlotForm", "providerSlotsList", "providerBlockedDateForm");
        String providerBlocked = mockMvc.perform(get("/dashboard/provider/availability/blocked")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerBlocked).contains("providerBlockedDateForm", "providerBlockedDatesList")
                .doesNotContain("providerSlotForm", "providerSlotsList", "providerRecurrenceForm");
        String providerProfile = mockMvc.perform(get("/dashboard/provider/profile")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerProfile).contains("providerProfileTitle")
                .doesNotContain("providerBookingsTitle", "providerOfferingsTitle", "providerSlotForm");
        String providerReports = mockMvc.perform(get("/dashboard/provider/reports")
                        .with(user(providerPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(providerReports).contains("providerReportTitle", "Pending requests")
                .doesNotContain("providerBookingsTitle", "providerOfferingsTitle", "providerSlotForm", "providerProfileTitle");
        mockMvc.perform(get("/dashboard/provider")
                        .with(user(seekerPhone).roles(AccountType.SEEKER.name())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
        mockMvc.perform(get("/api/providers/me/stats")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isForbidden());

        // Public profile never exposes private phone/email
        String publicHtml = mockMvc.perform(get("/provider/" + providerId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(publicHtml).contains("Experienced counsellor biography")
                .doesNotContain(providerPhone);
    }

    private ServiceEntity ensureService(ServiceCategory category, String type) {
        return serviceRepository.findByCategoryAndServiceType(category, type).orElseGet(() -> {
            ServiceEntity service = new ServiceEntity();
            service.setCategory(category);
            service.setServiceType(type);
            service.setDurationMinutes(30);
            service.setActive(true);
            return serviceRepository.save(service);
        });
    }

    private Long createAndVerifyIndependent(String providerPhone, Long serviceId) {
        Long providerId = providerManagementService.registerIndependentProviderByAdmin(
                independentRequest(providerPhone, serviceId), ADMIN);
        accountService.completeRequiredPasswordChange(providerPhone, "StrongPass123!");
        return providerId;
    }

    private RegisterIndependentProviderRequest independentRequest(String providerPhone, Long serviceId) {
        return new RegisterIndependentProviderRequest("Independent Provider", providerPhone, email(),
                "StrongPass123!", LanguageCode.EN, serviceId, "Support", ServiceMode.REMOTE,
                24, "Cancel 24h prior.", "Online", "National ID", "Diploma",
                null, 0, 24, "No-show policy", 24);
    }

    private String registerVerifiedSeeker() {
        String phone = phone();
        AuthRegistrationResponse registration = seekerRegistrationService.registerWithVerification(
                new RegisterSeekerRequest("Seeker", phone, email(), "StrongPass123!",
                        LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        return phone;
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 4_000_000 + SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "ind-provider" + SEQUENCE.incrementAndGet() + "@example.test";
    }
}
