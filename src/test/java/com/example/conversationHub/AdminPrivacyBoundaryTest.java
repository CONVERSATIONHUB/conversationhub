package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionRoleRepository;
import com.example.conversationHub.repository.InstitutionServiceCategoryRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.InstitutionRegistrationResult;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.SlotRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestIdentityConfiguration.class)
@Transactional
class AdminPrivacyBoundaryTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository userRepository;
    @Autowired private InstitutionRepository institutionRepository;
    @Autowired private InstitutionMembershipRepository membershipRepository;
    @Autowired private InstitutionRoleRepository roleRepository;
    @Autowired private InstitutionServiceCategoryRepository institutionServiceCategoryRepository;
    @Autowired private ProviderRepository providerRepository;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private InstitutionService institutionService;
    @Autowired private AccountService accountService;
    @Autowired private ProviderManagementService providerManagementService;
    @Autowired private AvailabilityService availabilityService;
    @Autowired private BookingService bookingService;
    @Autowired private SeekerRegistrationService registrationService;
    @Autowired private IdentityService identityService;
    @Autowired private TestIdentityConfiguration.RecordingIdentityNotificationService notifications;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void mainAdminCannotReadBookingsOrSchedulesEvenWithRetainedOperationalLinks() throws Exception {
        String managerPhone = phone();
        Long institutionId = createApprovedInstitution(managerPhone);
        Long providerId = createVerifiedProvider(institutionId, managerPhone);
        Long bookingId = createBooking(providerId, managerPhone);
        attachLegacyInstitutionMembership(institutionId);
        AppUser admin = userRepository.findByPhone(ADMIN).orElseThrow();
        admin.setProvider(providerManagementServiceProvider(providerId));
        userRepository.save(admin);

        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/bookings/institution")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/bookings/provider")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/providers/" + providerId + "/availability")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/bookings/" + bookingId + "/approve")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name()))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/bookings")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isNotFound());
        String aggregateCsv = mockMvc.perform(get("/api/admin/reports/bookings.csv")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(aggregateCsv).doesNotContain("bookingId", "seekerPhone", "seekerEmail");
    }

    @Test
    void adminUserListAndAggregateReportDoNotExposePrivateIdentityOrAppointmentFields() throws Exception {
        String managerPhone = phone();
        Long institutionId = createApprovedInstitution(managerPhone);
        Long providerId = createVerifiedProvider(institutionId, managerPhone);
        createBooking(providerId, managerPhone);
        AppUser seeker = userRepository.findAll().stream()
                .filter(user -> user.getAccountType() == AccountType.SEEKER)
                .findFirst()
                .orElseThrow();
        Long seekerId = seeker.getId();
        String seekerPhone = seeker.getPhone();

        String users = mockMvc.perform(get("/api/admin/users")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(users)
                .doesNotContain("test-admin@example.test", ADMIN, managerPhone, "Personal appointment note",
                        "\"accountType\":\"SEEKER\"", "\"id\":" + seekerId);
        String seekerFilter = mockMvc.perform(get("/api/admin/users")
                        .param("accountType", "SEEKER")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(seekerFilter).doesNotContain("\"accountType\":\"SEEKER\"", "\"id\":" + seekerId);

        String report = mockMvc.perform(get("/api/admin/reports/platform")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(report)
                .contains("institutionCount", "providerCount", "providersRegisteredByCurrentAdmin")
                .doesNotContain("bookingId", "seekerPhone", "seekerEmail",
                        "Personal appointment note", managerPhone, seekerPhone);
    }

    @Test
    void mainAdminCannotBrowseOrManageInstitutionManagerAccountRecords() throws Exception {
        String managerPhone = phone();
        Long institutionId = createApprovedInstitution(managerPhone);
        AppUser manager = userRepository.findByPhone(managerPhone).orElseThrow();
        var admin = user(ADMIN).roles(AccountType.MAIN_ADMIN.name());

        String accounts = mockMvc.perform(get("/api/admin/users").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(accounts).doesNotContain(managerPhone, "\"id\":" + manager.getId(),
                "\"accountType\":\"CENTER_MANAGER\"");

        mockMvc.perform(post("/api/admin/users/" + manager.getId() + "/active")
                        .with(admin).with(csrf())
                        .contentType("application/json").content("{\"active\":false}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/" + manager.getId() + "/role")
                        .with(admin).with(csrf())
                        .contentType("application/json")
                        .content("{\"accountType\":\"MAIN_ADMIN\",\"roleName\":\"MAIN_ADMIN\"}"))
                .andExpect(status().isForbidden());

        assertThat(institutionRepository.findById(institutionId).orElseThrow().getManager().getId())
                .isEqualTo(manager.getId());
        assertThat(userRepository.findById(manager.getId()).orElseThrow().isActive()).isTrue();
    }

    @Test
    void adminInstitutionListingOmitsManagerIdentityAndContactFields() throws Exception {
        String managerPhone = phone();
        String contactPhone = phone();
        String contactEmail = email();
        Long institutionId = institutionService.registerInstitution(
                new RegisterInstitutionRequest(
                        new InstitutionRequest("Governance Only Institution", InstitutionType.GOVERNMENT,
                                "Ilala", "Tanzania", "Dar es Salaam", contactPhone, contactEmail,
                                "Private staff address",
                                java.util.Set.of(ServiceCategory.INSTITUTIONAL)),
                        "Hidden Manager Name", managerPhone, email(), LanguageCode.EN),
                ADMIN);
        AppUser manager = userRepository.findByPhone(managerPhone).orElseThrow();
        assertThat(manager.getName()).isEqualTo("Hidden Manager Name");

        var admin = user(ADMIN).roles(AccountType.MAIN_ADMIN.name());
        String institutions = mockMvc.perform(get("/api/admin/institutions").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(institutions)
                .contains("Governance Only Institution", "\"id\":" + institutionId,
                        "\"status\":\"ACTIVE\"", "createdAt")
                .doesNotContain("Hidden Manager Name", managerPhone, contactPhone, contactEmail,
                        "Private staff address", "managerName", "contactPhone", "contactEmail",
                        "contactAddress");

        String byStatus = mockMvc.perform(get("/api/admin/institutions")
                        .param("status", "ACTIVE")
                        .with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(byStatus)
                .doesNotContain("Hidden Manager Name", "managerName", "contactPhone");

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/admin/institutions/" + institutionId + "/status")
                        .with(admin)
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"status\":\"SUSPENDED\",\"reason\":\"privacy boundary check\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/admin/institutions/" + institutionId + "/status")
                        .with(admin)
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"status\":\"ACTIVE\",\"reason\":\"reactivate\"}"))
                .andExpect(status().isOk());

        accountService.completeRequiredPasswordChange(managerPhone, "NewManagerPassword123!");
        String managerPage = mockMvc.perform(get("/dashboard/institution")
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(managerPage).contains("institutionOverviewTitle", "Governance Only Institution")
                .doesNotContain(contactPhone, contactEmail, "institutionProfileForm");
        String profilePage = mockMvc.perform(get("/dashboard/institution/profile")
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(profilePage).contains(contactPhone, contactEmail, "institutionProfileForm");
        mockMvc.perform(get("/dashboard/admin/settings")
                        .with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformSettingsUsesItsOwnAdminOnlyPage() throws Exception {
        String html = mockMvc.perform(get("/dashboard/admin/settings")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("adminDefaultLanguageForm", "/js/admin-settings.js")
                .doesNotContain("adminDashboard", "institutionProfileForm", "providerWorkspace");

        mockMvc.perform(get("/api/admin/settings/language")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.success").value(true));
    }

    @Test
    void adminInstitutionRegistrationActivatesInstitutionAndRemovesApprovalWorkflow() throws Exception {
        String managerPhone = phone();
        InstitutionRegistrationResult registration = createPendingInstitution(managerPhone);
        Long institutionId = registration.institutionId();
        String temporaryPassword = registration.temporaryPassword();
        assertThat(temporaryPassword).isNotBlank();
        assertThat(registration.toString()).doesNotContain(temporaryPassword).contains("[REDACTED]");
        var admin = user(ADMIN).roles(AccountType.MAIN_ADMIN.name());

        Institution institution = institutionRepository.findById(institutionId).orElseThrow();
        assertThat(institution.getStatus()).isEqualTo(InstitutionStatus.ACTIVE);
        assertThat(institution.getRegisteredBy().getPhone()).isEqualTo(ADMIN);
        assertThat(institution.getCountry()).isEqualTo("Tanzania");
        assertThat(institution.getRegion()).isEqualTo("Dar es Salaam");
        AppUser manager = userRepository.findByPhone(managerPhone).orElseThrow();
        assertThat(manager.isVerified()).isTrue();
        assertThat(manager.isMustChangePassword()).isTrue();
        assertThat(passwordEncoder.matches(temporaryPassword, manager.getPasswordHash())).isTrue();
        mockMvc.perform(get("/dashboard").with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/account/change-password"));
        accountService.completeRequiredPasswordChange(managerPhone, "PermanentManagerPass123!");
        AppUser activatedManager = userRepository.findByPhone(managerPhone).orElseThrow();
        assertThat(activatedManager.isMustChangePassword()).isFalse();
        assertThat(passwordEncoder.matches(temporaryPassword, activatedManager.getPasswordHash())).isFalse();
        mockMvc.perform(get("/dashboard").with(user(managerPhone).roles(AccountType.CENTER_MANAGER.name())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard/institution"));
        var managerMembership = membershipRepository
                .findByInstitution_IdAndUser_Id(institutionId, manager.getId()).orElseThrow();
        assertThat(managerMembership.isActive()).isTrue();
        assertThat(managerMembership.getRole().getSystemKey()).isEqualTo(InstitutionRole.SYSTEM_MANAGER);
        assertThat(institutionServiceCategoryRepository.findByInstitution_Id(institutionId))
                .extracting(category -> category.getCategory())
                .containsExactlyInAnyOrder(ServiceCategory.INSTITUTIONAL,
                        ServiceCategory.HEALTHCARE, ServiceCategory.COUNSELLING_COMFORTING,
                        ServiceCategory.PASTORAL);
        String laterInstitutionResponse = mockMvc.perform(get("/api/admin/institutions").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(laterInstitutionResponse).doesNotContain(temporaryPassword, managerPhone);

        mockMvc.perform(post("/api/admin/institutions/" + institutionId + "/reject")
                        .with(admin)
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminInstitutionRegistrationShowsCredentialOnceAndKeepsItOutOfPersistentData() throws Exception {
        String managerPhone = phone();
        var result = mockMvc.perform(post("/dashboard/admin/institutions/register")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name()))
                        .with(csrf())
                        .param("institutionName", "Manual Credential Institution")
                        .param("institutionType", InstitutionType.GOVERNMENT.name())
                        .param("institutionCountry", "Tanzania")
                        .param("institutionRegion", "Dar es Salaam")
                        .param("institutionLocation", "Ilala")
                        .param("institutionContactAddress", "Sample street, Ilala")
                        .param("institutionContactPhone", phone())
                        .param("serviceCategories", ServiceCategory.INSTITUTIONAL.name())
                        .param("managerName", "Manual Credential Manager")
                        .param("managerPhone", managerPhone)
                        .param("languageCode", LanguageCode.EN.name()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard/admin/institutions/registration-success"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();

        assertThat(result.getModelAndView().getModel()).doesNotContainKeys("institutionRegistration");
        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        String successPage = mockMvc.perform(get("/dashboard/admin/institutions/registration-success")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())).session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0"))
                .andReturn().getResponse().getContentAsString();
        assertThat(successPage).contains("Manual Credential Institution", managerPhone,
                "Copy credentials", "Copy password", "SMS and email delivery are not integrated");
        String temporaryPassword = successPage.replaceAll(
                "(?s).*id=\\\"registrationTemporaryPassword\\\"[^>]*value=\\\"([^\\\"]+)\\\".*", "$1");
        assertThat(temporaryPassword).isNotBlank();
        assertThat(notifications.temporaryPasswordIfRecorded(managerPhone)).isNull();
        AppUser manager = userRepository.findByPhone(managerPhone).orElseThrow();
        assertThat(manager.isMustChangePassword()).isTrue();
        assertThat(passwordEncoder.matches(temporaryPassword, manager.getPasswordHash())).isTrue();
        assertThat(manager.getPasswordHash()).doesNotContain(temporaryPassword);
        String subsequentPage = mockMvc.perform(get("/dashboard/admin/institutions")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(subsequentPage).doesNotContain(temporaryPassword);
        mockMvc.perform(get("/dashboard/admin/institutions/registration-success")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard/admin/institutions/new"));
    }

    @Test
    void institutionRegistrationRejectsMissingLocationAndInvalidContactBeforeCreatingAccount() {
        String managerPhone = phone();
        RegisterInstitutionRequest missingCountry = new RegisterInstitutionRequest(
                new InstitutionRequest("Incomplete Institution", InstitutionType.GOVERNMENT,
                        "Ilala", null, "Dar es Salaam", phone(), email(), "Physical address",
                        java.util.Set.of(ServiceCategory.INSTITUTIONAL)),
                "Manager", managerPhone, email(), LanguageCode.EN);
        assertThatThrownBy(() -> institutionService.registerInstitutionWithTemporaryCredential(
                missingCountry, ADMIN)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Country is required");
        assertThat(userRepository.findByPhone(managerPhone)).isEmpty();

        RegisterInstitutionRequest missingCategories = new RegisterInstitutionRequest(
                new InstitutionRequest("Missing Categories Institution", InstitutionType.GOVERNMENT,
                        "Ilala", "Tanzania", "Dar es Salaam", phone(), email(), "Physical address",
                        java.util.Set.of()),
                "Manager", managerPhone, email(), LanguageCode.EN);
        assertThatThrownBy(() -> institutionService.registerInstitutionWithTemporaryCredential(
                missingCategories, ADMIN)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("At least one service category is required");
        assertThat(userRepository.findByPhone(managerPhone)).isEmpty();

        RegisterInstitutionRequest invalidContact = new RegisterInstitutionRequest(
                new InstitutionRequest("Invalid Contact Institution", InstitutionType.GOVERNMENT,
                        "Ilala", "Tanzania", "Dar es Salaam", "not-a-phone", "bad-email",
                        "Physical address", java.util.Set.of(ServiceCategory.HEALTHCARE)),
                "Manager", managerPhone, email(), LanguageCode.EN);
        assertThatThrownBy(() -> institutionService.registerInstitutionWithTemporaryCredential(
                invalidContact, ADMIN)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Contact phone number format is invalid");
        assertThat(userRepository.findByPhone(managerPhone)).isEmpty();

        RegisterInstitutionRequest invalidEmail = new RegisterInstitutionRequest(
                new InstitutionRequest("Invalid Email Institution", InstitutionType.GOVERNMENT,
                        "Ilala", "Tanzania", "Dar es Salaam", phone(), "not-an-email",
                        "Physical address", java.util.Set.of(ServiceCategory.HEALTHCARE)),
                "Manager", managerPhone, email(), LanguageCode.EN);
        assertThatThrownBy(() -> institutionService.registerInstitutionWithTemporaryCredential(
                invalidEmail, ADMIN)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Contact email format is invalid");
        assertThat(userRepository.findByPhone(managerPhone)).isEmpty();
    }

    @Test
    void mainAdminInstitutionFormShowsRequiredFieldsAndFriendlyMultiSelectCategories() throws Exception {
        String html = mockMvc.perform(get("/dashboard/admin/institutions/new")
                        .with(user(ADMIN).roles(AccountType.MAIN_ADMIN.name())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("name=\"institutionCountry\"", "name=\"institutionRegion\"",
                "name=\"institutionLocation\"", "name=\"institutionContactAddress\"",
                "name=\"institutionContactPhone\"", "name=\"institutionContactEmail\"",
                "name=\"languageCode\"", "Institutional services", "Counselling and comforting",
                "Pastoral care", "SMS and email delivery are not integrated");
    }

    @Test
    void dedicatedAdminPagesRenderWithoutOperationalDashboard() throws Exception {
        var admin = user(ADMIN).roles(AccountType.MAIN_ADMIN.name());
        String providerPhone = phone();
        String providerEmail = email();
        Long providerId = createPendingIndependentProvider(providerPhone, providerEmail);
        assertThat(providerRepository.findById(providerId).orElseThrow().getUser().isMustChangePassword()).isTrue();
        mockMvc.perform(get("/dashboard/admin").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/dashboard/admin/institutions").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/dashboard/admin/providers").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/dashboard/admin/providers/" + providerId).with(admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/dashboard/admin/users").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/dashboard/admin/reports").with(admin)).andExpect(status().isOk());
        String providerResponse = mockMvc.perform(get("/api/admin/providers").with(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(providerResponse)
                .contains("totalProviders", "registeredByCurrentAdmin", "byCategory", "byLifecycleStatus")
                .doesNotContain(providerPhone, providerEmail, "Pending Provider", "identityDetails",
                        "qualifications", "\"id\":" + providerId, "\"name\":");
        mockMvc.perform(get("/api/admin/providers/" + providerId + "/verification").with(admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/providers/" + providerId + "/documents").with(admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/providers/" + providerId + "/documents/1").with(admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/providers/" + providerId + "/availability").with(admin))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/providers/" + providerId + "/deletion")
                        .with(admin)
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"deletionType\":\"PARTIAL\"}"))
                .andExpect(status().isForbidden());
    }

    private Long createPendingIndependentProvider(String providerPhone, String providerEmail) {
        providerManagementService.registerIndependentProviderByAdmin(
                new com.example.conversationHub.web.dto.AdminIndependentProviderRegistrationRequest(
                        "Pending Provider", providerPhone, providerEmail, LanguageCode.EN), ADMIN);
        var user = userRepository.findByPhone(providerPhone).orElseThrow();
        return providerRepository.findByUserId(user.getId()).orElseThrow().getId();
    }

    private InstitutionRegistrationResult createPendingInstitution(String managerPhone) {
        return institutionService.registerInstitutionWithTemporaryCredential(
                new RegisterInstitutionRequest(
                        new InstitutionRequest("Pending Privacy Institution", InstitutionType.GOVERNMENT,
                                "Ilala", "Tanzania", "Dar es Salaam", phone(), email(), "Sample address",
                                java.util.Set.of(ServiceCategory.INSTITUTIONAL,
                                        ServiceCategory.HEALTHCARE, ServiceCategory.COUNSELLING_COMFORTING,
                                        ServiceCategory.PASTORAL)),
                        "Manager", managerPhone, email(), LanguageCode.EN),
                ADMIN);
    }

    private Long createApprovedInstitution(String managerPhone) {
        Long id = institutionService.registerInstitution(
                new RegisterInstitutionRequest(
                        new InstitutionRequest("Privacy Test Institution", InstitutionType.GOVERNMENT,
                                "Ilala", "Tanzania", "Dar es Salaam", phone(), email(), "Sample address",
                                java.util.Set.of(ServiceCategory.INSTITUTIONAL)),
                        "Manager", managerPhone, email(), LanguageCode.EN),
                ADMIN);
        return id;
    }

    private Long createVerifiedProvider(Long institutionId, String managerPhone) {
        ServiceEntity service = serviceRepository
                .findByCategoryAndServiceType(ServiceCategory.INSTITUTIONAL, "Institutional appointment")
                .orElseThrow();
        Long id = providerManagementService.createInstitutionalProvider(institutionId, managerPhone,
                new CreateInstitutionalProviderRequest("Privacy Test Provider", service.getId(), "Counselling",
                        ServiceMode.IN_PERSON, 48, "Cancel before the day.", "Dar es Salaam", 0, 24,
                        "No-show rule", 24));
        assertThat(providerRepository.findById(id).orElseThrow().getUser()).isNull();
        return id;
    }

    private Long createBooking(Long providerId, String managerPhone) {
        LocalDateTime start = LocalDateTime.now().plusDays(2);
        Long slotId = availabilityService.createSlot(providerId, managerPhone,
                new SlotRequest(start, start.plusMinutes(30), 1, false));
        String seekerPhone = phone();
        var registration = registrationService.registerWithVerification(
                new RegisterSeekerRequest("Private Seeker", seekerPhone, email(),
                        "StrongPass123!", LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(),
                notifications.verificationCode(registration.challengeId()));
        return bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerId, slotId, "Personal appointment note",
                        false, null, null));
    }

    private void attachLegacyInstitutionMembership(Long institutionId) {
        AppUser admin = userRepository.findByPhone(ADMIN).orElseThrow();
        Institution institution = institutionRepository.findById(institutionId).orElseThrow();
        InstitutionRole managerRole = roleRepository
                .findByInstitution_IdAndSystemKey(institutionId, InstitutionRole.SYSTEM_MANAGER)
                .orElseThrow();
        InstitutionMembership membership = new InstitutionMembership();
        membership.setInstitution(institution);
        membership.setUser(admin);
        membership.setRole(managerRole);
        membership.setActive(true);
        membershipRepository.save(membership);
    }

    private com.example.conversationHub.domain.Provider providerManagementServiceProvider(Long providerId) {
        return providerRepository.findById(providerId).orElseThrow();
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 3000000 + SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "admin-privacy" + SEQUENCE.incrementAndGet() + "@example.test";
    }
}
