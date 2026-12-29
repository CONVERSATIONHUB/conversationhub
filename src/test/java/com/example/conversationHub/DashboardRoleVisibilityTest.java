package com.example.conversationHub;

import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.AccountService;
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
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.SlotRequest;
import com.example.conversationHub.web.dto.StaffRegistrationResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * Rendering coverage for backend-driven frontend role visibility: every user only sees
 * navigation links, dashboard sections and booking actions permitted by their backend role.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class DashboardRoleVisibilityTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private final Map<String, String> generatedStaffPasswords = new ConcurrentHashMap<>();

    @Autowired private MockMvc mockMvc;
    @Autowired private InstitutionService institutionService;
    @Autowired private InstitutionRoleService roleService;
    @Autowired private StaffService staffService;
    @Autowired private ProviderManagementService providerManagementService;
    @Autowired private AvailabilityService availabilityService;
    @Autowired private BookingService bookingService;
    @Autowired private SeekerRegistrationService seekerRegistrationService;
    @Autowired private IdentityService identityService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private AccountService accountService;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void mainAdminUsesDedicatedPlatformDashboardWithoutOperationalBookings() throws Exception {
        String html = mockMvc.perform(get("/dashboard/admin")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(html, "Platform Overview", "Platform Statistics", "Providers Registered by Current Main Admin",
                "/dashboard/admin/institutions", "/dashboard/admin/providers",
                "/dashboard/admin/reports", "/dashboard/admin/audit-logs",
                "Platform Management", "Platform Governance", "Active Providers",
                "Total Appointments (Aggregate)");
        assertThatDoesNotContain(html, "workspace-bookings", "workspace-institution-providers",
                "/dashboard/admin/users", "Platform Accounts",
                "seekerPhone", "attendeeName", "Search services", "Find Providers",
                "My Appointments", "data-nav-route=\"/providers\"", "Manage all",
                "Business contact:");

        mockMvc.perform(get("/dashboard/admin/audit-logs")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/dashboard").with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/dashboard/admin"));
    }

    @Test
    void institutionManagerGetsPermissionAwareOperationsScreen() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);

        String html = mockMvc.perform(get("/dashboard/institution")
                                .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();

        assertThatContains(html, "institutionOverviewTitle", "institutionSidebarMenu",
                "institutionSidebarToggle", "institutionSidebarSubmenu",
                "data-nav-route=\"/dashboard/institution\"",
                "data-nav-route=\"/dashboard/institution/profile\"",
                "data-nav-route=\"/dashboard/institution/staff\"");
        assertThatDoesNotContain(html, "institutionProfileForm", "institutionStaffTitle",
                "institutionRolesTitle", "createProviderForm", "Provider schedules",
                "Institution appointments", "Institution reports", "Institution audit log");

        String profileHtml = mockMvc.perform(get("/dashboard/institution/profile")
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(profileHtml, "institutionProfileForm");
        assertThatDoesNotContain(profileHtml, "institutionStaffTitle", "institutionRolesTitle",
                "createProviderForm", "institutionBookings");

        String staffHtml = mockMvc.perform(get("/dashboard/institution/staff")
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(staffHtml, "institutionStaffTitle", "staffCredentialDialog", "newStaffRole");
        assertThatDoesNotContain(staffHtml, "institutionProfileForm", "institutionRolesTitle",
                "createProviderForm", "institutionBookings");

        mockMvc.perform(get("/api/institutions/{institutionId}/audit-logs", institutionId)
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/institutions/{institutionId}/roles/assignable", institutionId)
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.success").value(true));
    }

    @Test
    void institutionManagerCanOpenHomeWithSidebarMenu() throws Exception {
        String managerPhone = phone();
        registerAndApprove(managerPhone);

        String html = mockMvc.perform(get("/")
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThatContains(html, "institutionSidebarToggle", "institutionSidebarSubmenu", "Institution operations");
    }

    @Test
    void reportViewerAndExporterSeeOnlyTheirPermittedReportControls() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long viewRole = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Report View Only", null,
                        Set.of(InstitutionPermission.REPORT_VIEW)));
        Long exportRole = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Report Export Only", null,
                        Set.of(InstitutionPermission.REPORT_EXPORT)));
        Long bothRole = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Report View and Export", null,
                        Set.of(InstitutionPermission.REPORT_VIEW, InstitutionPermission.REPORT_EXPORT)));

        String viewerPhone = createVerifiedStaff(institutionId, managerPhone, viewRole, "Report Viewer");
        String exporterPhone = createVerifiedStaff(institutionId, managerPhone, exportRole, "Report Exporter");
        String bothPhone = createVerifiedStaff(institutionId, managerPhone, bothRole, "Report Manager");

        assertReportControls(viewerPhone, true, false);
        assertReportControls(exporterPhone, false, true);
        assertReportControls(bothPhone, true, true);
    }

    private void assertReportControls(String staffPhone, boolean canView, boolean canExport) throws Exception {
        dashboard(staffPhone); // Finish the one-time password flow before opening institution workspace.
        String html = mockMvc.perform(get("/dashboard/institution/reports")
                        .with(user(staffPhone).roles(userRepository.findByPhone(staffPhone).orElseThrow()
                                .getAccountType().name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html.contains("Requests")).isEqualTo(canView);
        assertThat(html.contains("Download CSV")).isEqualTo(canExport);
    }

    private String createVerifiedStaff(Long institutionId, String managerPhone, Long roleId, String name) {
        String staffPhone = phone();
        var registration = staffService.createStaffWithTemporaryCredential(institutionId, managerPhone,
                new CreateStaffRequest(name, staffPhone, null, LanguageCode.EN, roleId));
        generatedStaffPasswords.put(staffPhone, registration.temporaryPassword());
        staffService.verify(institutionId, registration.staffUserId(), managerPhone);
        return staffPhone;
    }

    @Test
    void staffManagerWithoutRoleManageGetsOnlyAssignableRolesAndScopedUi() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long staffManagerRoleId = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Staff Coordinator", null,
                        Set.of(InstitutionPermission.STAFF_MANAGE,
                                InstitutionPermission.BOOKING_VIEW)));
        Long allowedRoleId = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Desk Viewer", null,
                        Set.of(InstitutionPermission.BOOKING_VIEW)));
        roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Finance Auditor", null,
                        Set.of(InstitutionPermission.REPORT_VIEW)));

        String coordinatorPhone = phone();
        Long coordinatorId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Coordinator", coordinatorPhone, null,
                        LanguageCode.EN, staffManagerRoleId));
        staffService.verify(institutionId, coordinatorId, managerPhone);
        accountService.completeRequiredPasswordChange(coordinatorPhone, "StrongPass123!");

        String html = mockMvc.perform(get("/dashboard/institution/staff")
                        .with(user(coordinatorPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(html, "institutionStaffTitle", "newStaffRole", "data-can-manage-staff=\"true\"");
        assertThatDoesNotContain(html, "institutionProfileForm", "institutionRolesTitle", "createProviderForm");

        mockMvc.perform(get("/api/institutions/{institutionId}/roles", institutionId)
                        .with(user(coordinatorPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isForbidden());

        String assignable = mockMvc.perform(get("/api/institutions/{institutionId}/roles/assignable", institutionId)
                        .with(user(coordinatorPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(assignable).contains("Desk Viewer", String.valueOf(allowedRoleId))
                .doesNotContain("Institution Manager", "Finance Auditor");
    }

    @Test
    void profileOnlyRoleCanOpenInstitutionOperationsForProfileEditingOnly() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long profileRoleId = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Profile Editor", null,
                        Set.of(InstitutionPermission.INSTITUTION_PROFILE_MANAGE)));
        String editorPhone = phone();
        Long editorId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Editor", editorPhone, null,
                        LanguageCode.EN, profileRoleId));
        staffService.verify(institutionId, editorId, managerPhone);
        accountService.completeRequiredPasswordChange(editorPhone, "StrongPass123!");

        String html = mockMvc.perform(get("/dashboard/institution/profile")
                        .with(user(editorPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(html, "institutionProfileForm", "data-nav-route=\"/dashboard/institution/profile\"");
        assertThatDoesNotContain(html, "institutionStaffTitle", "institutionRolesTitle",
                "createProviderForm", "scheduleTitle", "appointmentsTitle");
    }

    @Test
    void staffMustChangeGeneratedTemporaryPasswordBeforeUsingDashboard() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        String staffPhone = phone();
        StaffRegistrationResult registration = staffService.createStaffWithTemporaryCredential(institutionId, managerPhone,
                new CreateStaffRequest("New Staff", staffPhone, null, LanguageCode.EN, null));
        Long staffId = registration.staffUserId();
        staffService.verify(institutionId, staffId, managerPhone);

        var staff = userRepository.findByPhone(staffPhone).orElseThrow();
        String temporaryPassword = registration.temporaryPassword();
        assertThat(staff.isMustChangePassword()).isTrue();
        assertThat(staff.getPasswordHash()).isNotEqualTo(temporaryPassword);
        assertThat(passwordEncoder.matches(temporaryPassword, staff.getPasswordHash())).isTrue();
        assertThat(registration.toString()).doesNotContain(temporaryPassword).contains("[REDACTED]");
        assertThat(notifications.temporaryPasswordIfRecorded(staffPhone)).isNull();

        mockMvc.perform(get("/dashboard")
                        .with(user(staffPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/account/change-password"));

        mockMvc.perform(post("/account/change-password")
                        .with(user(staffPhone).roles(AccountType.APPOINTMENT_OFFICER.name()))
                        .with(csrf())
                        .param("newPassword", "ChangedPass123!")
                        .param("confirmPassword", "ChangedPass123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/dashboard"));
        assertThat(userRepository.findByPhone(staffPhone).orElseThrow().isMustChangePassword()).isFalse();
        mockMvc.perform(get("/dashboard")
                        .with(user(staffPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .redirectedUrl("/dashboard/institution"));
    }

    @Test
    void staffRegistrationReturnsOneNoStoreCredentialOnlyToAuthorizedInstitutionManager() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        String staffPhone = phone();
        String requestBody = "{\"name\":\"One Time Staff\",\"phone\":\"" + staffPhone
                + "\",\"email\":null,\"languageCode\":\"EN\",\"roleId\":null}";

        var created = mockMvc.perform(post("/api/institutions/{id}/staff", institutionId)
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        String temporaryPassword = created.replaceAll(
                "(?s).*\\\"temporaryPassword\\\":\\\"([^\\\"]+)\\\".*", "$1");
        assertThat(temporaryPassword).isNotBlank().doesNotContain("temporaryPassword");
        var staff = userRepository.findByPhone(staffPhone).orElseThrow();
        assertThat(passwordEncoder.matches(temporaryPassword, staff.getPasswordHash())).isTrue();
        assertThat(staff.getPasswordHash()).doesNotContain(temporaryPassword);
        assertThat(staff.isMustChangePassword()).isTrue();
        assertThat(staff.isVerified()).isFalse();
        assertThat(notifications.temporaryPasswordIfRecorded(staffPhone)).isNull();

        mockMvc.perform(post("/api/institutions/{id}/staff", institutionId)
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name()))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/institutions/{id}/staff/{staffId}/credentials", institutionId, staff.getId())
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isNotFound());
        String staffListing = mockMvc.perform(get("/api/institutions/{id}/staff", institutionId)
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(staffListing).doesNotContain(temporaryPassword, "temporaryPassword");

        String otherManagerPhone = phone();
        registerAndApprove(otherManagerPhone);
        String unauthorizedStaffPhone = phone();
        String unauthorizedBody = "{\"name\":\"Unauthorized Staff\",\"phone\":\"" + unauthorizedStaffPhone
                + "\",\"email\":null,\"languageCode\":\"EN\",\"roleId\":null}";
        mockMvc.perform(post("/api/institutions/{id}/staff", institutionId)
                        .with(user(otherManagerPhone).roles(AccountType.CENTER_MANAGER.name()))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(unauthorizedBody))
                .andExpect(status().isForbidden());
        assertThat(userRepository.findByPhone(unauthorizedStaffPhone)).isEmpty();
        mockMvc.perform(post("/api/institutions/{id}/staff", institutionId)
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name()))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(unauthorizedBody))
                .andExpect(status().isForbidden());
    }

    @Test
    void seekerSeesOnlySeekerWorkspace() throws Exception {
        String seekerPhone = registerVerifiedSeeker();

        String html = dashboard(seekerPhone);

        assertThatContains(html,
                "id=\"seeker-dashboard\"",
                "data-nav-route=\"/dashboard/appointments\"",
                "data-nav-route=\"/dashboard/account\"",
                "id=\"profileMenuToggle\"",
                "id=\"profileMenuPanel\"",
                "Search services",
                "data-nav-route=\"/providers\"");
        assertThatDoesNotContain(html,
                "id=\"workspace-overview\"",
                "id=\"workspace-bookings\"",
                "id=\"workspace-institution-providers\"",
                "id=\"workspace-pending-institutions\"",
                "id=\"workspace-audit\"",
                "id=\"workspace-manage\"",
                "data-nav-hash=\"workspace-audit\"");

        String appointments = mockMvc.perform(get("/dashboard/appointments")
                        .with(user(seekerPhone).roles(AccountType.SEEKER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(appointments, "seekerAppointmentList", "seekerAppointmentSearch",
                "seekerAppointmentStatus", "seekerRescheduleDialog");
        assertThatDoesNotContain(appointments, "seekerUpcomingPreview", "seeker-notifications-title",
                "seeker-settings-title");

        String notifications = mockMvc.perform(get("/dashboard/notifications")
                        .with(user(seekerPhone).roles(AccountType.SEEKER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(notifications, "seeker-notifications-title", "notification-center.js");
        assertThatDoesNotContain(notifications, "seekerAppointmentList", "seeker-profile-title");

        String account = mockMvc.perform(get("/dashboard/account")
                        .with(user(seekerPhone).roles(AccountType.SEEKER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(account, "seeker-profile-title", "seeker-settings-title");
        assertThatDoesNotContain(account, "seekerAppointmentList", "seeker-notifications-title");
    }

    @Test
    void databaseAccountContextWinsOverAStaleSessionAuthority() throws Exception {
        var account = userRepository.findByPhone(ADMIN).orElseThrow();
        account.setAccountType(AccountType.SEEKER);
        userRepository.saveAndFlush(account);

        mockMvc.perform(get("/dashboard").with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/dashboard").with(user(ADMIN).roles(
                        AccountType.MAIN_ADMIN.name(), AccountType.SEEKER.name())))
                .andExpect(status().isUnauthorized());

        String html = mockMvc.perform(get("/dashboard").with(user(ADMIN).roles(AccountType.SEEKER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(html, "id=\"seeker-dashboard\"", "Welcome", "Test Administrator", "Seeker");
        assertThatDoesNotContain(html, "id=\"workspace-pending-institutions\"",
                "data-nav-route=\"/dashboard/admin\"", "MAIN ADMIN</div>");
    }

    @Test
    void unauthenticatedApiRequestsReturnUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void guestsCanReachLoginAndRegistrationPagesAndForms() throws Exception {
        String home = mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(home, "href=\"/login\"", "href=\"/register\"");

        String login = mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(login, "action=\"/login\"", "name=\"username\"", "name=\"password\"",
                "id=\"loginPassword\"", "data-login-password-toggle", "data-eye-icon", "data-eye-off-icon");

        String registration = mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThatContains(registration, "Create your Seeker Account", "action=\"/register/seeker\"",
                "name=\"password\"", "id=\"confirmPassword\"", "name=\"email\"",
                "data-password-toggle=\"seekerPassword\"", "data-password-toggle=\"confirmPassword\"",
                "data-eye-icon", "data-eye-off-icon",
                "Terms of Service", "Privacy Policy", "Trusted appointments. Human support.");
        assertThatDoesNotContain(registration, "20%", "Register an institution",
                "Apply as independent provider", "href=\"/register/provider\"", "INSTITUTIONS",
                "INDEPENDENT SERVICE PROVIDERS", "institutionRegistrationInfo", "providerRegistrationInfo");

        mockMvc.perform(get("/register/provider")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register"));
        mockMvc.perform(post("/api/auth/register/provider/independent").with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicRegistrationAlwaysCreatesOnlyASeekerEvenIfPrivilegedTypeIsSubmitted() throws Exception {
        String phone = phone();
        mockMvc.perform(post("/api/auth/register/seeker").with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"Public User\",\"phone\":\"" + phone
                                + "\",\"email\":\"\",\"password\":\"SafePassword123\","
                                + "\"languageCode\":\"EN\",\"consentGiven\":true,"
                                + "\"accountType\":\"MAIN_ADMIN\",\"role\":\"MAIN_ADMIN\"}"))
                .andExpect(status().isCreated());

        assertThat(userRepository.findByPhone(phone).orElseThrow().getAccountType())
                .isEqualTo(AccountType.SEEKER);
    }

    @Test
    void viewOnlyRoleSeesAssignedScopeWithoutDecisionActions() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long providerOne = createAndVerifyProvider(institutionId, managerPhone, "Alpha");
        Long providerTwo = createAndVerifyProvider(institutionId, managerPhone, "Beta");
        Long bookingOne = createBooking(providerOne, managerPhone);
        Long bookingTwo = createBooking(providerTwo, managerPhone);

        Long viewerRoleId = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Appointment Viewer", null,
                        Set.of(InstitutionPermission.BOOKING_VIEW,
                                InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)));
        String viewerPhone = phone();
        var viewerRegistration = staffService.createStaffWithTemporaryCredential(institutionId, managerPhone,
                new CreateStaffRequest("Viewer", viewerPhone, null,
                        LanguageCode.EN, viewerRoleId));
        Long viewerId = viewerRegistration.staffUserId();
        generatedStaffPasswords.put(viewerPhone, viewerRegistration.temporaryPassword());
        staffService.verify(institutionId, viewerId, managerPhone);
        staffService.setAssignedProviders(institutionId, viewerId, List.of(providerOne), managerPhone);

        String html = dashboard(viewerPhone);

        assertThatContains(html, "institutionOverviewTitle",
                "data-nav-route=\"/dashboard/institution/appointments\"",
                "Appointment Viewer");
        assertThatDoesNotContain(html,
                "Alpha Provider", "Beta Provider", "institutionBookings",
                "id=\"workspace-pending-institutions\"",
                "id=\"workspace-audit\"",
                "Appointments: decisions");

        String appointments = mockMvc.perform(get("/dashboard/institution/appointments")
                        .with(user(viewerPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(appointments, "appointmentsTitle", "institutionBookings",
                "data-can-view-bookings=\"true\"", "data-can-decide-bookings=\"false\"");
        assertThatDoesNotContain(appointments, "institutionProfileForm", "institutionStaffTitle",
                "institutionRolesTitle", "createProviderForm");
        mockMvc.perform(get("/dashboard/institution/roles")
                        .with(user(viewerPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isForbidden());
    }

    @Test
    void defaultOfficerSeesDecisionsOnlyForAssignedProvider() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long providerOne = createAndVerifyProvider(institutionId, managerPhone, "Alpha");
        Long providerTwo = createAndVerifyProvider(institutionId, managerPhone, "Beta");
        Long bookingOne = createBooking(providerOne, managerPhone);
        Long bookingTwo = createBooking(providerTwo, managerPhone);

        String officerPhone = phone();
        var officerRegistration = staffService.createStaffWithTemporaryCredential(institutionId, managerPhone,
                new CreateStaffRequest("Receptionist", officerPhone, null,
                        LanguageCode.EN, null));
        Long officerId = officerRegistration.staffUserId();
        generatedStaffPasswords.put(officerPhone, officerRegistration.temporaryPassword());
        staffService.verify(institutionId, officerId, managerPhone);
        staffService.setAssignedProviders(institutionId, officerId, List.of(providerOne), managerPhone);

        String html = dashboard(officerPhone);

        assertThatContains(html, "institutionOverviewTitle",
                "data-nav-route=\"/dashboard/institution/appointments\"");
        assertThatDoesNotContain(html,
                "Alpha Provider", "Beta Provider", "institutionBookings",
                "id=\"workspace-pending-institutions\"", "id=\"workspace-audit\"");
        String appointmentPage = mockMvc.perform(get("/dashboard/institution/appointments")
                        .with(user(officerPhone).roles(AccountType.APPOINTMENT_OFFICER.name())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThatContains(appointmentPage, "appointmentsTitle", "institutionBookings",
                "data-can-view-bookings=\"true\"", "data-can-decide-bookings=\"true\"");
        assertThatDoesNotContain(appointmentPage, "institutionProfileForm", "institutionStaffTitle",
                "institutionRolesTitle", "createProviderForm");
    }

    @Test
    void managerSeesInstitutionOversightWithoutPlatformAdminSections() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        createAndVerifyProvider(institutionId, managerPhone, "Alpha");

        String html = dashboard(managerPhone);

        assertThatContains(html,
                "institutionOverviewTitle",
                "id=\"profileMenuToggle\"",
                "id=\"profileMenuPanel\"",
                "class=\"profile-menu-link\"",
                "Log out",
                "data-nav-route=\"/dashboard/account\"");
        assertThatDoesNotContain(html,
                "app-sidebar-logout",
                "Search services",
                "data-nav-route=\"/providers\"",
                "id=\"workspace-pending-institutions\"",
                "id=\"workspace-pending-providers\"",
                "id=\"workspace-manage\"",
                "id=\"workspace-audit\"", "institutionBookings",
                "institutionProfileForm", "institutionStaffTitle");
    }

    @Test
    void institutionManagedProviderRecordsDoNotCreateLoginAccounts() {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long providerId = createAndVerifyProvider(institutionId, managerPhone, "Alpha");
        Provider provider = providerRepository.findById(providerId).orElseThrow();
        assertThat(provider.getUser()).isNull();
        assertThat(provider.isActive()).isTrue();
        assertThat(provider.getLifecycleStatus()).isEqualTo(ProviderLifecycleStatus.ACTIVE);
        assertThat(provider.isPublished()).isTrue();
    }

    @Test
    void institutionManagersRetainScopedAccessToInstitutionalProviderRecords() throws Exception {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long ownProviderId = createAndVerifyProvider(institutionId, managerPhone, "Alpha");
        Long otherProviderId = createAndVerifyProvider(institutionId, managerPhone, "Beta");
        String html = mockMvc.perform(get("/api/institutions/{institutionId}/providers", institutionId)
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Alpha Provider", "Beta Provider")
                .doesNotContain("userId", "verificationStatus", "pendingReverification");
        assertThat(providerRepository.findById(ownProviderId).orElseThrow().getUser()).isNull();
        assertThat(providerRepository.findById(otherProviderId).orElseThrow().getUser()).isNull();
    }

    private String dashboard(String phone) throws Exception {
        var accountUser = userRepository.findByPhone(phone).orElseThrow();
        if (accountUser.isMustChangePassword()) {
            accountService.completeRequiredPasswordChange(phone, generatedStaffPasswords.remove(phone));
        }
        AccountType accountType = accountUser.getAccountType();
        var request = user(phone).roles(accountType.name());
        var firstResponse = mockMvc.perform(get("/dashboard").with(request))
                .andReturn().getResponse();
        if (firstResponse.getStatus() >= 300 && firstResponse.getStatus() < 400) {
            String location = firstResponse.getRedirectedUrl();
            return mockMvc.perform(get(location).with(request))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
        }
        return firstResponse.getContentAsString();
    }

    private void assertThatContains(String html, String... fragments) {
        for (String fragment : fragments) {
            assertThat(html)
                    .as("Expected rendered dashboard to contain: %s", fragment)
                    .contains(fragment);
        }
    }

    private void assertThatDoesNotContain(String html, String... fragments) {
        for (String fragment : fragments) {
            assertThat(html)
                    .as("Expected rendered dashboard not to contain: %s", fragment)
                    .doesNotContain(fragment);
        }
    }

    private Long registerAndApprove(String managerPhone) {
        Long id = institutionService.registerInstitution(
                new RegisterInstitutionRequest(institutionRequest(), "Manager", managerPhone,
                        email(), LanguageCode.EN), ADMIN);
        if (userRepository.findByPhone(managerPhone).orElseThrow().isMustChangePassword()) {
            accountService.completeRequiredPasswordChange(managerPhone, "TestChangedPass123!");
        }
        return id;
    }

    private InstitutionRequest institutionRequest() {
        return new InstitutionRequest("Visibility Institution", InstitutionType.GOVERNMENT,
                "Ilala", "Tanzania", "Dar es Salaam", phone(), email(), "Sample address",
                Set.of(ServiceCategory.INSTITUTIONAL));
    }

    private Long createAndVerifyProvider(Long institutionId, String managerPhone, String label) {
        ServiceEntity service = serviceRepository
                .findByCategoryAndServiceType(ServiceCategory.INSTITUTIONAL, "Institutional appointment")
                .orElseThrow();
        Long providerId = providerManagementService.createInstitutionalProvider(institutionId,
                managerPhone, new CreateInstitutionalProviderRequest(label + " Provider", service.getId(),
                        "Leadership", ServiceMode.IN_PERSON, 48, "Cancel before the day.", "Dar es Salaam",
                        0, 24,
                        "No-show rule", 24));
        return providerId;
    }

    private Long createBooking(Long providerId, String managerPhone) {
        Long slotId = availabilityService.createSlot(providerId, managerPhone,
                slot(LocalDateTime.now().plusDays(1)));
        String seekerPhone = registerVerifiedSeeker();
        return bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, slotId, null, false, null, null));
    }

    private String registerVerifiedSeeker() {
        String phone = phone();
        AuthRegistrationResponse registration = seekerRegistrationService.registerWithVerification(
                new RegisterSeekerRequest("Seeker", phone, email(), "Pass12345!",
                        LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        return phone;
    }

    private SlotRequest slot(LocalDateTime start) {
        return new SlotRequest(start, start.plusMinutes(30), 1, false);
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 2000000 + SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "visibility" + SEQUENCE.incrementAndGet() + "@example.test";
    }
}
