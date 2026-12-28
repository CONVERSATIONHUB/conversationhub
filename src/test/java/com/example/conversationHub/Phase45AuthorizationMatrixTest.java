package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionRoleRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.InstitutionRoleService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.StaffService;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.CreateStaffRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.InstitutionRoleRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.SlotRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

/**
 * Phase 4.5 authorization matrix: every user category against every major dashboard/API
 * category, plus instant revocation and DTO-manipulation checks.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class Phase45AuthorizationMatrixTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AppUserRepository userRepository;
    @Autowired private InstitutionRepository institutionRepository;
    @Autowired private InstitutionMembershipRepository membershipRepository;
    @Autowired private InstitutionRoleRepository roleRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private InstitutionService institutionService;
    @Autowired private InstitutionRoleService roleService;
    @Autowired private StaffService staffService;
    @Autowired private AccountService accountService;
    @Autowired private ProviderManagementService providerManagementService;
    @Autowired private AvailabilityService availabilityService;
    @Autowired private BookingService bookingService;
    @Autowired private SeekerRegistrationService seekerRegistrationService;
    @Autowired private IdentityService identityService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;

    @Test
    void mainAdminCannotAccessOperationalDashboardsOrPrivateRecordsEvenWithRetainedLinks() throws Exception {
        InstitutionFixture institution = registerApprovedInstitution("Admin Boundary");
        Long providerId = createInstitutionalProvider(institution.id(), institution.managerPhone(), "Alpha");
        String providerPhone = phoneOf(providerId);
        BookingFixture booking = createBooking(providerId, providerPhone, "Private seeker note");
        Long independentId = createVerifiedIndependentProvider("Admin Boundary Independent");
        String independentPhone = phoneOf(independentId);
        BookingFixture independentBooking = createBooking(independentId, independentPhone, "Private independent note");

        // Retained historical membership and provider association must not grant operational access.
        AppUser admin = userRepository.findByPhone(ADMIN).orElseThrow();
        admin.setProvider(providerRepository.findById(providerId).orElseThrow());
        userRepository.save(admin);
        attachLegacyManagerMembership(institution.id(), admin);

        deniedPage(get("/dashboard/institution"), ADMIN, AccountType.MAIN_ADMIN);
        deniedPage(get("/dashboard/provider"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/institutions/" + institution.id() + "/staff"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/institutions/" + institution.id() + "/roles"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/institutions/" + institution.id() + "/providers"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/institutions/" + institution.id() + "/reports"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/institutions/" + institution.id() + "/reports/bookings.csv"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/reports/institutions/" + institution.id()), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/bookings/institution"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/bookings/" + booking.bookingId()), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/bookings/" + independentBooking.bookingId()), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(post("/api/bookings/" + booking.bookingId() + "/approve").with(csrf()), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/providers/" + providerId + "/availability"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/providers/" + providerId + "/blocked-dates"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/providers/me"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/api/providers/me/stats"), ADMIN, AccountType.MAIN_ADMIN);
        forbidden(get("/book/" + providerId), ADMIN, AccountType.MAIN_ADMIN);

        mockMvc.perform(get("/dashboard/admin").with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk());
        String platform = mockMvc.perform(get("/api/admin/reports/platform")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(platform).doesNotContain("Private seeker note", booking.seekerPhone(), providerPhone);
        String csv = mockMvc.perform(get("/api/admin/reports/bookings.csv")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).doesNotContain("Private seeker note", booking.seekerPhone(), "seekerPhone");
    }

    @Test
    void seekerCannotReadOtherSeekerRecordsOrAdministrativeAndProviderData() throws Exception {
        InstitutionFixture institution = registerApprovedInstitution("Seeker Boundary");
        Long providerId = createInstitutionalProvider(institution.id(), institution.managerPhone(), "Seeker Provider");
        BookingFixture ownBooking = createBooking(providerId, phoneOf(providerId), "Own appointment note");
        BookingFixture otherBooking = createBooking(providerId, phoneOf(providerId), "Other seeker private note");
        String otherSeekerPhone = otherBooking.seekerPhone();
        String otherSeekerEmail = userRepository.findByPhone(otherSeekerPhone).orElseThrow().getEmail();
        AccountType seekerRole = AccountType.SEEKER;

        String mine = mockMvc.perform(get("/api/bookings/mine")
                        .with(user(ownBooking.seekerPhone()).roles(seekerRole.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(mine).contains("Own appointment note")
                .doesNotContain("Other seeker private note", otherSeekerEmail);

        forbidden(get("/api/bookings/" + otherBooking.bookingId()), ownBooking.seekerPhone(), seekerRole);
        forbidden(post("/api/bookings/" + otherBooking.bookingId() + "/withdraw").with(csrf()),
                ownBooking.seekerPhone(), seekerRole);
        forbidden(post("/api/bookings/" + otherBooking.bookingId() + "/cancel").with(csrf()),
                ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/bookings/institution"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/bookings/provider"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/providers/me"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/providers/" + providerId + "/availability"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/institutions/" + institution.id() + "/staff"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/institutions/" + institution.id() + "/reports"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/dashboard/admin"), ownBooking.seekerPhone(), seekerRole);
        deniedPage(get("/dashboard/institution"), ownBooking.seekerPhone(), seekerRole);
        forbidden(get("/api/admin/users"), ownBooking.seekerPhone(), seekerRole);

        String me = mockMvc.perform(get("/api/me")
                        .with(user(ownBooking.seekerPhone()).roles(seekerRole.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(me).contains(ownBooking.seekerPhone()).doesNotContain(otherSeekerPhone, otherSeekerEmail);

        // Legitimate seeker booking page remains available.
        mockMvc.perform(get("/book/{providerId}", providerId).param("institution", institution.id().toString())
                        .with(user(ownBooking.seekerPhone()).roles(seekerRole.name())))
                .andExpect(status().isOk());
    }

    @Test
    void independentProviderIsIsolatedFromOtherProvidersAndInstitutionOperations() throws Exception {
        InstitutionFixture institution = registerApprovedInstitution("Provider Boundary");
        Long institutionalId = createInstitutionalProvider(institution.id(), institution.managerPhone(), "Institution Alpha");
        BookingFixture institutionalBooking = createBooking(institutionalId, phoneOf(institutionalId),
                "Institutional private note");
        Long ownIndependentId = createVerifiedIndependentProvider("Own Independent");
        String ownIndependentPhone = phoneOf(ownIndependentId);
        Long otherIndependentId = createVerifiedIndependentProvider("Other Independent");
        String otherIndependentPhone = phoneOf(otherIndependentId);
        BookingFixture otherIndependentBooking = createBooking(otherIndependentId, otherIndependentPhone,
                "Other provider private note");

        forbidden(get("/api/bookings/" + institutionalBooking.bookingId()), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/bookings/" + otherIndependentBooking.bookingId()), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/bookings/institution"), ownIndependentPhone, AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/providers/" + institutionalId + "/availability"), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/providers/" + otherIndependentId + "/availability"), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/providers/" + otherIndependentId + "/blocked-dates"), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/institutions/" + institution.id() + "/providers"), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/api/institutions/" + institution.id() + "/reports"), ownIndependentPhone,
                AccountType.INDEPENDENT_PROVIDER);
        deniedPage(get("/dashboard/institution"), ownIndependentPhone, AccountType.INDEPENDENT_PROVIDER);
        forbidden(get("/dashboard/admin"), ownIndependentPhone, AccountType.INDEPENDENT_PROVIDER);

        String ownProfile = mockMvc.perform(get("/api/providers/me")
                        .with(user(ownIndependentPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(ownProfile).contains("Own Independent Provider").doesNotContain(otherIndependentPhone);
        mockMvc.perform(get("/api/providers/me/stats")
                        .with(user(ownIndependentPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/providers/" + ownIndependentId + "/availability")
                        .with(user(ownIndependentPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/dashboard/provider")
                        .with(user(ownIndependentPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/bookings/provider")
                        .with(user(ownIndependentPhone).roles(AccountType.INDEPENDENT_PROVIDER.name())))
                .andExpect(status().isOk());
    }

    @Test
    void institutionStaffAreBoundedByInstitutionPermissionAndAssignedProviderScope() throws Exception {
        InstitutionFixture institutionA = registerApprovedInstitution("Staff Scope A");
        InstitutionFixture institutionB = registerApprovedInstitution("Staff Scope B");
        Long providerA1 = createInstitutionalProvider(institutionA.id(), institutionA.managerPhone(), "A1");
        Long providerA2 = createInstitutionalProvider(institutionA.id(), institutionA.managerPhone(), "A2");
        String providerA1Phone = phoneOf(providerA1);
        String providerA2Phone = phoneOf(providerA2);
        Long providerB1 = createInstitutionalProvider(institutionB.id(), institutionB.managerPhone(), "B1");
        String providerB1Phone = phoneOf(providerB1);
        BookingFixture bookingA1 = createBooking(providerA1, providerA1Phone, "A1 appointment");
        BookingFixture bookingA2 = createBooking(providerA2, providerA2Phone, "A2 appointment");
        BookingFixture bookingB1 = createBooking(providerB1, providerB1Phone, "B1 appointment");

        Long receptionistRoleId = roleService.createRole(institutionA.id(), institutionA.managerPhone(),
                new InstitutionRoleRequest("Scoped Receptionist", null,
                        Set.of(InstitutionPermission.BOOKING_VIEW,
                                InstitutionPermission.BOOKING_DECIDE,
                                InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)));
        StaffFixture receptionist = createStaff(institutionA.id(), institutionA.managerPhone(),
                "Receptionist", receptionistRoleId, List.of(providerA1));
        AccountType staffRole = AccountType.APPOINTMENT_OFFICER;

        forbidden(get("/api/institutions/" + institutionA.id() + "/staff"), receptionist.phone(), staffRole);
        forbidden(get("/api/institutions/" + institutionA.id() + "/roles"), receptionist.phone(), staffRole);
        forbidden(get("/api/institutions/" + institutionA.id() + "/reports"), receptionist.phone(), staffRole);
        forbidden(get("/api/institutions/" + institutionB.id() + "/providers"), receptionist.phone(), staffRole);
        forbidden(get("/api/bookings/" + bookingA2.bookingId()), receptionist.phone(), staffRole);
        forbidden(get("/api/bookings/" + bookingB1.bookingId()), receptionist.phone(), staffRole);
        forbidden(get("/api/providers/" + providerA2 + "/availability"), receptionist.phone(), staffRole);
        forbidden(get("/api/providers/" + providerB1 + "/availability"), receptionist.phone(), staffRole);
        forbidden(get("/api/providers/" + providerB1 + "/blocked-dates"), receptionist.phone(), staffRole);
        forbidden(get("/dashboard/admin"), receptionist.phone(), staffRole);
        forbidden(get("/api/providers/me"), receptionist.phone(), staffRole);

        String institutionProviders = mockMvc.perform(
                        get("/api/institutions/" + institutionA.id() + "/providers")
                                .with(user(receptionist.phone()).roles(staffRole.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(institutionProviders).contains("A1 Provider")
                .doesNotContain("A2 Provider", providerA1Phone, providerA2Phone);

        String institutionBookings = mockMvc.perform(get("/api/bookings/institution")
                        .with(user(receptionist.phone()).roles(staffRole.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(institutionBookings).contains("A1 appointment")
                .doesNotContain("A2 appointment", "B1 appointment");

        mockMvc.perform(get("/api/bookings/" + bookingA1.bookingId())
                        .with(user(receptionist.phone()).roles(staffRole.name())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/providers/" + providerA1 + "/availability")
                        .with(user(receptionist.phone()).roles(staffRole.name())))
                .andExpect(status().isOk());

        // A view-only role can see assigned bookings but cannot decide or export CSV.
        Long viewerRoleId = roleService.createRole(institutionA.id(), institutionA.managerPhone(),
                new InstitutionRoleRequest("View Only", null,
                        Set.of(InstitutionPermission.BOOKING_VIEW,
                                InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)));
        StaffFixture viewer = createStaff(institutionA.id(), institutionA.managerPhone(),
                "Viewer", viewerRoleId, List.of(providerA1));
        forbidden(post("/api/bookings/" + bookingA1.bookingId() + "/approve").with(csrf()),
                viewer.phone(), staffRole);
        forbidden(get("/api/institutions/" + institutionA.id() + "/reports/bookings.csv"),
                viewer.phone(), staffRole);
        mockMvc.perform(get("/api/bookings/institution")
                        .with(user(viewer.phone()).roles(staffRole.name())))
                .andExpect(status().isOk());
    }

    @Test
    void removedStaffDeactivatedRolesAndSuspendedInstitutionsLoseAccessImmediately() throws Exception {
        InstitutionFixture institution = registerApprovedInstitution("Revocation");
        Long providerId = createInstitutionalProvider(institution.id(), institution.managerPhone(), "Revocation Provider");
        BookingFixture booking = createBooking(providerId, phoneOf(providerId), "Revocation appointment");
        AccountType staffRole = AccountType.APPOINTMENT_OFFICER;

        Long removableRoleId = roleService.createRole(institution.id(), institution.managerPhone(),
                new InstitutionRoleRequest("Temp Viewer", null, Set.of(InstitutionPermission.BOOKING_VIEW)));
        StaffFixture removable = createStaff(institution.id(), institution.managerPhone(),
                "Removable", removableRoleId, List.of(providerId));
        mockMvc.perform(get("/api/bookings/institution")
                        .with(user(removable.phone()).roles(staffRole.name())))
                .andExpect(status().isOk());
        staffService.removeStaff(institution.id(), removable.userId(), institution.managerPhone());
        deniedPage(get("/dashboard/institution"), removable.phone(), staffRole);
        forbidden(get("/api/bookings/institution"), removable.phone(), staffRole);
        forbidden(get("/api/bookings/" + booking.bookingId()), removable.phone(), staffRole);

        Long reportRoleId = roleService.createRole(institution.id(), institution.managerPhone(),
                new InstitutionRoleRequest("Report Viewer", null, Set.of(InstitutionPermission.REPORT_VIEW)));
        StaffFixture reportViewer = createStaff(institution.id(), institution.managerPhone(),
                "Report Viewer", reportRoleId, List.of(providerId));
        mockMvc.perform(get("/api/institutions/" + institution.id() + "/reports")
                        .with(user(reportViewer.phone()).roles(staffRole.name())))
                .andExpect(status().isOk());
        roleService.setRoleActive(institution.id(), reportRoleId, institution.managerPhone(), false);
        forbidden(get("/api/institutions/" + institution.id() + "/reports"), reportViewer.phone(), staffRole);
        roleService.setRoleActive(institution.id(), reportRoleId, institution.managerPhone(), true);
        mockMvc.perform(get("/api/institutions/" + institution.id() + "/reports")
                        .with(user(reportViewer.phone()).roles(staffRole.name())))
                .andExpect(status().isOk());

        institutionService.changeStatus(institution.id(), InstitutionStatus.SUSPENDED,
                ADMIN, "Compliance review");
        deniedPage(get("/dashboard/institution"), institution.managerPhone(), AccountType.CENTER_MANAGER);
        forbidden(get("/api/institutions/" + institution.id() + "/providers"),
                institution.managerPhone(), AccountType.CENTER_MANAGER);
        forbidden(get("/api/institutions/" + institution.id() + "/reports"),
                reportViewer.phone(), staffRole);
        forbidden(get("/api/bookings/institution"), institution.managerPhone(), AccountType.CENTER_MANAGER);
        forbidden(get("/api/bookings/" + booking.bookingId()), institution.managerPhone(), AccountType.CENTER_MANAGER);
    }

    @Test
    void guestsAccessPublicCatalogueOnlyAndCannotSubmitBookings() throws Exception {
        InstitutionFixture institution = registerApprovedInstitution("Public Boundary");
        Long providerId = createInstitutionalProvider(institution.id(), institution.managerPhone(), "Public Provider");
        String providerPhone = phoneOf(providerId);
        Long slotId = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(3).plusMinutes(30),
                        1, false));

        for (String path : List.of("/dashboard", "/dashboard/admin", "/dashboard/admin/institutions",
                "/dashboard/institution", "/dashboard/provider", "/api/me", "/api/bookings/mine",
                "/api/admin/users", "/api/institutions/" + institution.id() + "/staff",
                "/api/providers/me", "/api/notifications")) {
            int status = mockMvc.perform(get(path)).andReturn().getResponse().getStatus();
            assertThat(status).as("Guest must be rejected at %s", path).isIn(302, 401, 403);
        }
        int submitStatus = mockMvc.perform(post("/api/bookings").with(csrf())
                        .contentType("application/json")
                        .content("{\"providerId\":" + providerId + ",\"slotId\":" + slotId + "}"))
                .andReturn().getResponse().getStatus();
        assertThat(submitStatus).isIn(302, 401, 403);

        String publicProviders = mockMvc.perform(get("/api/public/providers"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(publicProviders).doesNotContain("Public Provider")
                .doesNotContain(providerPhone, "identityDetails", "qualifications");
        String selectedProviders = mockMvc.perform(get("/api/public/providers")
                        .param("institutionId", institution.id().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(selectedProviders).contains("Public Provider");
        mockMvc.perform(get("/api/public/providers/" + providerId)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/public/providers/" + providerId)
                        .param("institutionId", institution.id().toString()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/providers/" + providerId + "/slots"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/public/providers/" + providerId + "/slots")
                        .param("institutionId", institution.id().toString()))
                .andExpect(status().isOk());

        String generalDirectory = mockMvc.perform(get("/providers"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(generalDirectory).doesNotContain("Public Provider");
        String institutionDirectory = mockMvc.perform(get("/providers")
                        .param("institution", institution.id().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(institutionDirectory).contains("Public Provider", "?institution=" + institution.id());

        mockMvc.perform(get("/provider/" + providerId)).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/provider/" + providerId).param("institution", institution.id().toString()))
                .andExpect(status().isOk());
        String categoryInstitutions = mockMvc.perform(get("/category/INSTITUTIONAL/institutions"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(categoryInstitutions).contains("Public Boundary").doesNotContain("Public Provider");
        String institutionProfile = mockMvc.perform(get("/institutions/" + institution.id()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(institutionProfile).contains("Public Provider", "?institution=" + institution.id());
        String home = mockMvc.perform(get("/")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(home).doesNotContain("Public Provider");
    }

    @Test
    void clientSuppliedIdsAccountTypesAndRolesCannotEscalatePrivileges() throws Exception {
        InstitutionFixture institutionA = registerApprovedInstitution("DTO A");
        InstitutionFixture institutionB = registerApprovedInstitution("DTO B");
        String seekerPhone = createVerifiedSeeker();
        String otherSeekerPhone = createVerifiedSeeker();
        Long seekerUserId = userRepository.findByPhone(seekerPhone).orElseThrow().getId();
        Long otherSeekerUserId = userRepository.findByPhone(otherSeekerPhone).orElseThrow().getId();
        Long providerId = createInstitutionalProvider(institutionA.id(), institutionA.managerPhone(), "DTO Provider");
        Long slotId = availabilityService.createSlot(providerId, phoneOf(providerId),
                new SlotRequest(LocalDateTime.now().plusDays(4), LocalDateTime.now().plusDays(4).plusMinutes(30),
                        1, false));

        forbidden(post("/api/admin/users/" + otherSeekerUserId + "/role").with(csrf())
                        .contentType("application/json")
                        .content("{\"accountType\":\"MAIN_ADMIN\",\"role\":\"MAIN_ADMIN\"}"),
                seekerPhone, AccountType.SEEKER);
        forbidden(post("/api/institutions/" + institutionA.id() + "/staff").with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"Fake\",\"phone\":\"" + phone()
                                + "\",\"languageCode\":\"EN\"}"),
                seekerPhone, AccountType.SEEKER);
        forbidden(post("/api/institutions/" + institutionA.id() + "/roles").with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"Fake Admin\",\"permissions\":[\"ROLE_MANAGE\"]}"),
                seekerPhone, AccountType.SEEKER);
        forbidden(post("/api/auth/register/institution").with(csrf())
                        .contentType("application/json")
                        .content("{\"institution\":{\"name\":\"Fake\",\"type\":\"GOVERNMENT\","
                                + "\"location\":\"Ilala\",\"country\":\"Tanzania\",\"region\":\"Dar es Salaam\",\"contactPhone\":\"" + phone()
                                + "\",\"contactEmail\":\"" + email() + "\",\"contactAddress\":\"Addr\","
                                + "\"serviceCategories\":[\"INSTITUTIONAL\"]},"
                                + "\"managerName\":\"Fake\",\"managerPhone\":\"" + phone()
                                + "\",\"managerEmail\":\"" + email() + "\","
                                + "\"languageCode\":\"EN\"}"),
                seekerPhone, AccountType.SEEKER);
        forbidden(post("/api/institutions/" + institutionB.id() + "/staff").with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"Cross\",\"phone\":\"" + phone()
                                + "\",\"languageCode\":\"EN\"}"),
                institutionA.managerPhone(), AccountType.CENTER_MANAGER);

        // Booking DTOs with injected user/account fields still bind to the authenticated seeker.
        Long bookingId = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, slotId, "Legitimate note", false, null, null));
        Long tamperedSlot = availabilityService.createSlot(providerId, phoneOf(providerId),
                new SlotRequest(LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusMinutes(30),
                        1, false));
        String tampered = mockMvc.perform(post("/api/bookings").with(csrf())
                        .with(user(seekerPhone).roles(AccountType.SEEKER.name()))
                        .contentType("application/json")
                        .content("{\"seekerId\":" + otherSeekerUserId + ",\"userId\":" + otherSeekerUserId
                                + ",\"accountType\":\"MAIN_ADMIN\",\"providerId\":" + providerId
                                + ",\"slotId\":" + tamperedSlot + ",\"bookingForOther\":false,"
                                + "\"message\":\"Tampered\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(tampered).doesNotContain("\"seekerId\":" + otherSeekerUserId);

        String myBookings = mockMvc.perform(get("/api/bookings/mine")
                        .with(user(seekerPhone).roles(AccountType.SEEKER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(myBookings).contains("\"id\":" + bookingId, "Legitimate note", "Tampered");
        String otherMine = mockMvc.perform(get("/api/bookings/mine")
                        .with(user(otherSeekerPhone).roles(AccountType.SEEKER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(otherMine).doesNotContain("Legitimate note", "Tampered");
        assertThat(userRepository.findByPhone(seekerPhone).orElseThrow().getAccountType())
                .isEqualTo(AccountType.SEEKER);

        // Main Admin registration endpoint works for MAIN_ADMIN only.
        String managerPhone = phone();
        String adminRegistrationResponse = mockMvc.perform(post("/api/auth/register/institution").with(csrf())
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name()))
                        .contentType("application/json")
                        .content("{\"institution\":{\"name\":\"Admin Registered\",\"type\":\"GOVERNMENT\","
                                + "\"location\":\"Ilala\",\"country\":\"Tanzania\",\"region\":\"Dar es Salaam\",\"contactPhone\":\"" + phone()
                                + "\",\"contactEmail\":\"" + email() + "\",\"contactAddress\":\"Addr\","
                                + "\"serviceCategories\":[\"INSTITUTIONAL\"]},"
                                + "\"managerName\":\"Manager\",\"managerPhone\":\"" + managerPhone
                                + "\",\"managerEmail\":\"" + email() + "\","
                        + "\"languageCode\":\"EN\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        assertThat(adminRegistrationResponse)
                .contains("temporaryPassword", "loginIdentifier", managerPhone);
        String managerTemporaryPassword = adminRegistrationResponse.replaceAll(
                "(?s).*\\\"temporaryPassword\\\":\\\"([^\\\"]+)\\\".*", "$1");
        assertThat(managerTemporaryPassword).isNotBlank();
        AppUser registeredManager = userRepository.findByPhone(managerPhone).orElseThrow();
        assertThat(passwordEncoder.matches(managerTemporaryPassword, registeredManager.getPasswordHash())).isTrue();
        String laterAdminInstitutionResponse = mockMvc.perform(get("/api/admin/institutions")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(laterAdminInstitutionResponse)
                .doesNotContain(managerTemporaryPassword, "managerName", "contactPhone",
                        "contactEmail", "contactAddress");
    }

    @Test
    void institutionBookingCsvMasksSeekerContactUnlessBookingDecideIsGranted() throws Exception {
        InstitutionFixture institution = registerApprovedInstitution("CSV Privacy");
        Long providerId = createInstitutionalProvider(institution.id(), institution.managerPhone(), "CSV Provider");
        BookingFixture booking = createBooking(providerId, phoneOf(providerId), "Confidential appointment note");
        String seekerPhone = booking.seekerPhone();
        String seekerEmail = userRepository.findByPhone(seekerPhone).orElseThrow().getEmail();

        String managerCsv = mockMvc.perform(get("/api/institutions/" + institution.id() + "/reports/bookings.csv")
                        .with(user(institution.managerPhone()).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(managerCsv).contains("Confidential appointment note", seekerPhone, seekerEmail);

        Long exporterRoleId = roleService.createRole(institution.id(), institution.managerPhone(),
                new InstitutionRoleRequest("Scoped Exporter", null,
                        Set.of(InstitutionPermission.REPORT_VIEW,
                                InstitutionPermission.REPORT_EXPORT,
                                InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)));
        StaffFixture exporter = createStaff(institution.id(), institution.managerPhone(),
                "Scoped Exporter", exporterRoleId, List.of(providerId));
        String exporterCsv = mockMvc.perform(get("/api/institutions/" + institution.id() + "/reports/bookings.csv")
                        .with(user(exporter.phone()).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(exporterCsv).contains("CSV Provider Provider")
                .doesNotContain("Confidential appointment note", seekerPhone, seekerEmail);
    }

    private void forbidden(MockHttpServletRequestBuilder request, String username, AccountType accountType)
            throws Exception {
        mockMvc.perform(request.with(user(username).roles(accountType.name())))
                .andExpect(status().isForbidden());
    }

    /** MVC pages either return 403 or redirect away from the restricted workspace. */
    private void deniedPage(MockHttpServletRequestBuilder request, String username, AccountType accountType)
            throws Exception {
        int status = mockMvc.perform(request.with(user(username).roles(accountType.name())))
                .andReturn().getResponse().getStatus();
        assertThat(status).as("Restricted dashboard page must be denied").isIn(302, 403);
    }

    private InstitutionFixture registerApprovedInstitution(String label) {
        String managerPhone = phone();
        Long id = institutionService.registerInstitution(
                new RegisterInstitutionRequest(new InstitutionRequest(label + " Institution",
                        InstitutionType.GOVERNMENT, "Ilala", "Tanzania", "Dar es Salaam",
                        phone(), email(), "Sample address",
                        Set.of(ServiceCategory.INSTITUTIONAL)),
                        "Manager", managerPhone, email(), LanguageCode.EN), ADMIN);
        if (userRepository.findByPhone(managerPhone).orElseThrow().isMustChangePassword()) {
            accountService.completeRequiredPasswordChange(managerPhone, "TestChangedPass123!");
        }
        return new InstitutionFixture(id, managerPhone);
    }

    private Long createInstitutionalProvider(Long institutionId, String managerPhone, String label) {
        ServiceEntity service = serviceRepository
                .findByCategoryAndServiceType(ServiceCategory.INSTITUTIONAL, "Institutional appointment")
                .orElseThrow();
        Long providerId = providerManagementService.createInstitutionalProvider(institutionId, managerPhone,
                new CreateInstitutionalProviderRequest(label + " Provider", service.getId(), "Counselling",
                        ServiceMode.IN_PERSON, 48, "Cancel before the day.", "Dar es Salaam", 0, 24,
                        "No-show rule", 24));
        return providerId;
    }

    private Long createVerifiedIndependentProvider(String label) {
        ServiceEntity service = serviceRepository
                .findByCategoryAndServiceType(ServiceCategory.COUNSELLING_COMFORTING, "Counselling")
                .orElseThrow();
        Long providerId = providerManagementService.registerIndependentProviderByAdmin(
                new RegisterIndependentProviderRequest(label + " Provider", phone(), email(),
                        "StrongPass123!", LanguageCode.EN, service.getId(), "Counselling",
                        ServiceMode.REMOTE, 24, "Cancel before the day.", "Remote",
                        "Identity checked", "Counselling qualification", "ref-phase45",
                        0, 24, "No-show policy", 24), ADMIN);
        Provider verified = providerRepository.findById(providerId).orElseThrow();
        verified.setVerificationStatus(com.example.conversationHub.domain.enums.VerificationStatus.VERIFIED);
        verified.setLifecycleStatus(ProviderLifecycleStatus.ACTIVE);
        verified.setActive(true);
        verified.setPublished(true);
        verified.getUser().setVerified(true);
        userRepository.save(verified.getUser());
        providerRepository.save(verified);
        if (verified.getUser().isMustChangePassword()) {
            accountService.completeRequiredPasswordChange(verified.getUser().getPhone(),
                    "TestChangedPass123!");
        }
        return providerId;
    }

    private String createVerifiedSeeker() {
        String seekerPhone = phone();
        AuthRegistrationResponse registration = seekerRegistrationService.registerWithVerification(
                new RegisterSeekerRequest("Seeker", seekerPhone, email(),
                        "StrongPass123!", LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        return seekerPhone;
    }

    private BookingFixture createBooking(Long providerId, String providerPhone, String note) {
        LocalDateTime start = LocalDateTime.now().plusDays(2).plusHours(SEQUENCE.get() % 8);
        Long slotId = availabilityService.createSlot(providerId, providerPhone,
                new SlotRequest(start, start.plusMinutes(30), 1, false));
        String seekerPhone = createVerifiedSeeker();
        Long bookingId = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, slotId, note, false, null, null));
        return new BookingFixture(bookingId, seekerPhone, slotId);
    }

    private StaffFixture createStaff(Long institutionId, String managerPhone, String name,
                                     Long roleId, List<Long> assignedProviders) {
        String staffPhone = phone();
        var registration = staffService.createStaffWithTemporaryCredential(institutionId, managerPhone,
                new CreateStaffRequest(name, staffPhone, null, LanguageCode.EN, roleId));
        Long staffUserId = registration.staffUserId();
        staffService.verify(institutionId, staffUserId, managerPhone);
        if (assignedProviders != null) {
            staffService.setAssignedProviders(institutionId, staffUserId, assignedProviders, managerPhone);
        }
        accountService.completeRequiredPasswordChange(staffPhone, registration.temporaryPassword());
        return new StaffFixture(staffUserId, staffPhone);
    }

    private void attachLegacyManagerMembership(Long institutionId, AppUser user) {
        var membership = new com.example.conversationHub.domain.InstitutionMembership();
        membership.setInstitution(institutionRepository.findById(institutionId).orElseThrow());
        membership.setUser(user);
        membership.setRole(roleRepository.findByInstitution_IdAndSystemKey(
                institutionId, com.example.conversationHub.domain.InstitutionRole.SYSTEM_MANAGER).orElseThrow());
        membership.setActive(true);
        membershipRepository.save(membership);
    }

    private String phoneOf(Long providerId) {
        Provider provider = providerRepository.findById(providerId).orElseThrow();
        return provider.getUser() != null ? provider.getUser().getPhone()
                : provider.getRegisteredBy().getPhone();
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 5000000 + SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "phase45-" + SEQUENCE.incrementAndGet() + "@example.test";
    }

    private record InstitutionFixture(Long id, String managerPhone) {}
    private record BookingFixture(Long bookingId, String seekerPhone, Long slotId) {}
    private record StaffFixture(Long userId, String phone) {}
}
