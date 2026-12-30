package com.example.conversationHub.web.controller;

import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.BookingStatus;
import com.example.conversationHub.domain.enums.AdminDeletionType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AdminQueryService;
import com.example.conversationHub.service.AdminEntityDeletionService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.CurrentUserService;
import com.example.conversationHub.service.IdentityNotificationException;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.InvalidIdentityTokenException;
import com.example.conversationHub.service.InstitutionAccessService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.InstitutionServiceCatalogService;
import com.example.conversationHub.service.NotificationService;
import com.example.conversationHub.service.ProfileService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.PublicCatalogService;
import com.example.conversationHub.service.ReportingService;
import com.example.conversationHub.service.RateLimitExceededException;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.StaffService;
import com.example.conversationHub.service.UserAdminService;
import com.example.conversationHub.service.WebRoleVisibilityService;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.AdminIndependentProviderRegistrationRequest;
import com.example.conversationHub.web.dto.AdminEntityDeletionRequest;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.ManagedProviderView;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.RoleVisibilityView;
import com.example.conversationHub.web.exception.ForbiddenException;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Controller
public class PageController {

    private final PublicCatalogService catalogService;
    private final BookingService bookingService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final InstitutionService institutionService;
    private final ProviderManagementService providerManagementService;
    private final AdminQueryService adminQueryService;
    private final AdminEntityDeletionService adminEntityDeletionService;
    private final SeekerRegistrationService seekerRegistrationService;
    private final IdentityService identityService;
    private final ServiceRepository serviceRepository;
    private final InstitutionAccessService accessService;
    private final CurrentUserService currentUserService;
    private final WebRoleVisibilityService roleVisibilityService;
    private final ReportingService reportingService;
    private final UserAdminService userAdminService;
    private final StaffService staffService;
    private final InstitutionServiceCatalogService serviceCatalogService;

    public PageController(PublicCatalogService catalogService,
                          BookingService bookingService,
                          ProfileService profileService,
                          NotificationService notificationService,
                          InstitutionService institutionService,
                          ProviderManagementService providerManagementService,
                          AdminQueryService adminQueryService,
                          AdminEntityDeletionService adminEntityDeletionService,
                          SeekerRegistrationService seekerRegistrationService,
                          IdentityService identityService,
                          ServiceRepository serviceRepository,
                          InstitutionAccessService accessService,
                          CurrentUserService currentUserService,
                          WebRoleVisibilityService roleVisibilityService,
                          ReportingService reportingService,
                          UserAdminService userAdminService,
                          StaffService staffService,
                          InstitutionServiceCatalogService serviceCatalogService) {
        this.catalogService = catalogService;
        this.bookingService = bookingService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.institutionService = institutionService;
        this.providerManagementService = providerManagementService;
        this.adminQueryService = adminQueryService;
        this.adminEntityDeletionService = adminEntityDeletionService;
        this.seekerRegistrationService = seekerRegistrationService;
        this.identityService = identityService;
        this.serviceRepository = serviceRepository;
        this.accessService = accessService;
        this.currentUserService = currentUserService;
        this.roleVisibilityService = roleVisibilityService;
        this.reportingService = reportingService;
        this.userAdminService = userAdminService;
        this.staffService = staffService;
        this.serviceCatalogService = serviceCatalogService;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("homeProviders", catalogService.listVerifiedProviders().stream().limit(6).toList());
        return "pages/index";
    }

    @GetMapping("/privacy-policy")
    public String privacyPolicy() {
        return "pages/privacy-policy";
    }

    @GetMapping("/terms-of-service")
    public String termsOfService() {
        return "pages/terms-of-service";
    }

    @GetMapping("/services")
    public String services(Model model) {
        model.addAttribute("services", catalogService.listServices());
        return "pages/services";
    }

    @GetMapping("/providers")
    public String providers(@RequestParam(required = false) String q,
                            @RequestParam(required = false) String category,
                            @RequestParam(required = false) String specialization,
                            @RequestParam(required = false) String institution,
                            @RequestParam(required = false) String location,
                            @RequestParam(required = false) String availability,
                            @RequestParam(required = false) String pricing,
                            @RequestParam(defaultValue = "relevance") String sort,
                            Model model) {
        ServiceCategory selectedCategory = null;
        Long institutionId = null;
        try {
            if (category != null && !category.isBlank()) {
                selectedCategory = ServiceCategory.valueOf(category);
            }
        } catch (IllegalArgumentException ignored) {
            category = "";
        }
        try {
            if (institution != null && !institution.isBlank()) {
                institutionId = Long.valueOf(institution);
            }
        } catch (NumberFormatException ignored) {
            institution = "";
        }

        String selectedAvailability = "available".equals(availability) || "unavailable".equals(availability) ? availability : "";
        String selectedPricing = "free".equalsIgnoreCase(pricing) || "paid".equalsIgnoreCase(pricing)
                ? pricing.toLowerCase(Locale.ROOT) : "";
        String selectedSort = "name".equals(sort) || "availability".equals(sort) ? sort : "relevance";

        var results = catalogService.search(q, selectedCategory, institutionId, location, specialization,
                null, null, null, selectedAvailability, selectedPricing, selectedSort);

        model.addAttribute("providers", results.providers());
        model.addAttribute("institutions", catalogService.listApprovedInstitutions());
        model.addAttribute("selectedInstitutionId", institutionId);
        model.addAttribute("categories", ServiceCategory.values());
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("category", category == null ? "" : category);
        model.addAttribute("specialization", specialization == null ? "" : specialization);
        model.addAttribute("institution", institution == null ? "" : institution);
        model.addAttribute("location", location == null ? "" : location);
        model.addAttribute("availability", selectedAvailability);
        model.addAttribute("pricing", selectedPricing);
        model.addAttribute("sort", selectedSort);
        return "pages/providers";
    }

    @GetMapping("/institutions")
    public String institutions(@RequestParam(required = false) String category, Model model) {
        ServiceCategory selected = null;
        if (category != null && !category.isBlank()) {
            try {
                selected = ServiceCategory.valueOf(category.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                selected = null;
            }
        }
        model.addAttribute("category", selected);
        model.addAttribute("categories", ServiceCategory.values());
        model.addAttribute("institutions", catalogService.listPublicInstitutions(selected));
        return "pages/institutions";
    }

    @GetMapping("/category/{category}/institutions")
    public String institutionsByCategory(@PathVariable String category, Model model) {
        try {
            ServiceCategory selected = ServiceCategory.valueOf(category.toUpperCase(Locale.ROOT));
            model.addAttribute("category", selected);
            model.addAttribute("categories", ServiceCategory.values());
            model.addAttribute("institutions", catalogService.listPublicInstitutions(selected));
            return "pages/institutions";
        } catch (IllegalArgumentException ex) {
            return institutions(null, model);
        }
    }

    @GetMapping("/institutions/{institutionId}")
    public String institutionProfile(@PathVariable Long institutionId, Model model) {
        var institution = catalogService.findPublicInstitution(institutionId);
        if (institution == null) {
            return "redirect:/providers";
        }
        model.addAttribute("institution", institution);
        model.addAttribute("institutionProviders", catalogService.listVerifiedProvidersForInstitution(institutionId));
        return "pages/institution-profile";
    }

    @GetMapping("/provider/{providerId}")
    public String providerProfile(@PathVariable Long providerId,
                                  @RequestParam(required = false) Long institution,
                                  Model model) {
        try {
            var provider = catalogService.getProviderDetail(providerId, institution);
            model.addAttribute("provider", provider);
            var directoryEntry = catalogService.listVerifiedProviders().stream()
                    .filter(p -> providerId.equals(p.id()))
                    .findFirst()
                    .orElse(new com.example.conversationHub.web.dto.ProviderView(
                            providerId, provider.name(), provider.specialisation(), null,
                            provider.responseDeadlineHours(), provider.cancellationRule(),
                            provider.serviceType(), provider.affiliation(), provider.location(),
                            provider.serviceCharge(), provider.mode(), provider.availableSlots(),
                            provider.hasAvailableSlots(), false, null, null));
            model.addAttribute("providerDirectoryEntry", directoryEntry);
            model.addAttribute("providerHasAvailability", provider.hasAvailableSlots());
            model.addAttribute("providerSlots", catalogService.listAvailableSlots(providerId, institution));
            model.addAttribute("institutionContextId", provider.affiliation() == null ? null : institution);
            return "pages/provider-profile";
        } catch (Exception ex) {
            return "redirect:/providers";
        }
    }

    @GetMapping("/appointment/request/{providerId}")
    public String appointmentRequestPrompt(@PathVariable Long providerId,
                                           @RequestParam(required = false) Long institution,
                                           @RequestParam(required = false) Long offering,
                                           Authentication authentication,
                                           HttpSession session,
                                           Model model) {
        try {
            var provider = catalogService.getProviderDetail(providerId, institution);
            if (authentication != null && authentication.isAuthenticated()
                    && !"anonymousUser".equals(authentication.getPrincipal())) {
                return "redirect:/book/" + providerId + bookingQuery(institution, offering);
            }
            session.setAttribute("conversationHubAppointmentTarget", "/book/" + providerId
                    + bookingQuery(institution, offering));
            model.addAttribute("provider", provider);
            return "pages/appointment-sign-in";
        } catch (Exception ex) {
            return "redirect:/providers";
        }
    }

    @GetMapping("/search")
    public String search(@RequestParam(required = false, defaultValue = "") String q,
                         @RequestParam(required = false) String category,
                         @RequestParam(required = false) String availability,
                         @RequestParam(required = false) String pricing,
                         @RequestParam(required = false) String location,
                         @RequestParam(required = false) String date,
                         @RequestParam(required = false) String timeFrom,
                         @RequestParam(required = false) String timeTo,
                         @RequestParam(required = false) String institution,
                         @RequestParam(required = false) String specialization,
                         @RequestParam(defaultValue = "relevance") String sort,
                         @RequestParam(required = false) String clear,
                         Model model) {
        if ("category".equals(clear)) category = null;
        if ("availability".equals(clear)) availability = null;
        if ("location".equals(clear)) location = null;
        if ("date".equals(clear)) date = null;
        if ("time".equals(clear)) {
            timeFrom = null;
            timeTo = null;
        }
        if ("institution".equals(clear)) institution = null;
        if ("specialization".equals(clear)) specialization = null;
        if ("sort".equals(clear)) sort = "relevance";

        ServiceCategory selectedCategory = null;
        Long selectedInstitution = null;
        LocalDate selectedDate = null;
        LocalTime selectedTimeFrom = null;
        LocalTime selectedTimeTo = null;
        String warning = null;

        try {
            if (category != null && !category.isBlank()) {
                selectedCategory = ServiceCategory.valueOf(category);
            }
        } catch (IllegalArgumentException ex) {
            warning = "search.warning.category";
        }
        try {
            if (institution != null && !institution.isBlank()) {
                selectedInstitution = Long.valueOf(institution);
            }
        } catch (NumberFormatException ex) {
            warning = "search.warning.institution";
        }
        try {
            if (date != null && !date.isBlank()) {
                selectedDate = LocalDate.parse(date);
            }
        } catch (DateTimeParseException ex) {
            warning = "search.warning.date";
        }
        try {
            if (timeFrom != null && !timeFrom.isBlank()) {
                selectedTimeFrom = LocalTime.parse(timeFrom);
            }
        } catch (DateTimeParseException ex) {
            warning = "search.warning.timeFrom";
        }
        try {
            if (timeTo != null && !timeTo.isBlank()) {
                selectedTimeTo = LocalTime.parse(timeTo);
            }
        } catch (DateTimeParseException ex) {
            warning = "search.warning.timeTo";
        }
        if (selectedTimeFrom != null && selectedTimeTo != null && !selectedTimeTo.isAfter(selectedTimeFrom)) {
            warning = "search.warning.timeRange";
            selectedTimeTo = null;
        }

        String selectedAvailability = "available".equals(availability) || "unavailable".equals(availability) ? availability : "";
        String selectedPricing = "free".equalsIgnoreCase(pricing) || "paid".equalsIgnoreCase(pricing)
                ? pricing.toLowerCase(Locale.ROOT) : "";
        String selectedSort = "name".equals(sort) || "availability".equals(sort) ? sort : "relevance";

        var results = catalogService.search(q, selectedCategory, selectedInstitution, location, specialization,
                selectedDate, selectedTimeFrom, selectedTimeTo, selectedAvailability, selectedPricing, selectedSort);

        model.addAttribute("q", q);
        model.addAttribute("category", category == null ? "" : category);
        model.addAttribute("availability", selectedAvailability);
        model.addAttribute("pricing", selectedPricing);
        model.addAttribute("location", location == null ? "" : location);
        model.addAttribute("date", date == null ? "" : date);
        model.addAttribute("timeFrom", timeFrom == null ? "" : timeFrom);
        model.addAttribute("timeTo", timeTo == null ? "" : timeTo);
        model.addAttribute("institution", institution == null ? "" : institution);
        model.addAttribute("specialization", specialization == null ? "" : specialization);
        model.addAttribute("sort", selectedSort);
        model.addAttribute("categories", ServiceCategory.values());
        model.addAttribute("allInstitutions", results.institutionOptions());
        model.addAttribute("results", results);
        model.addAttribute("warning", warning);
        return "pages/search";
    }

    @GetMapping("/register")
    public String register(Model model) {
        if (!model.containsAttribute("seeker")) {
            model.addAttribute("seeker", new RegisterSeekerRequest("", "", "", "", LanguageCode.EN));
        }
        return "auth/register";
    }

    @GetMapping("/register/provider")
    public String redirectProviderRegistrationToSeekerRegistration() {
        return "redirect:/register";
    }

    @GetMapping({"/dashboard/provider", "/dashboard/provider/{page}", "/dashboard/provider/availability/{page}"})
    public String providerDashboard(Authentication authentication, Model model,
                                    @org.springframework.web.bind.annotation.PathVariable(required = false) String page) {
        String username = authentication.getName();
        var me = profileService.me(username);
        if (me.accountType() != AccountType.INDEPENDENT_PROVIDER) {
            return "redirect:/dashboard";
        }
        String selectedPage = page == null ? "overview" : page;
        if ("schedules".equals(selectedPage)) selectedPage = "working-schedule";
        if (List.of("schedule", "weekly", "working-schedules").contains(selectedPage)) {
            selectedPage = "working-schedule";
        } else if (List.of("create", "slots", "availability-slots").contains(selectedPage)) {
            selectedPage = "availability";
        } else if (List.of("blocked", "availability-blocked", "unavailable-dates").contains(selectedPage)) {
            selectedPage = "unavailable";
        }
        if (!List.of("overview", "appointments", "profile", "services", "working-schedule",
                "availability", "unavailable", "reports").contains(selectedPage)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }
        var profile = providerManagementService.getOwnProviderProfile(username);
        var stats = providerManagementService.getOwnProviderStats(username);
        List<String> missingProfileItems = new java.util.ArrayList<>();
        if (profile.specialisation() == null || profile.specialisation().isBlank()) missingProfileItems.add("Specialisation");
        if (profile.biography() == null || profile.biography().isBlank()) missingProfileItems.add("Biography");
        if (profile.certifications() == null || profile.certifications().isBlank()) missingProfileItems.add("Certifications");
        if (profile.serviceMode() != ServiceMode.REMOTE
                && (profile.location() == null || profile.location().isBlank())) missingProfileItems.add("In-person location");
        if (stats.activeOfferings() == 0) missingProfileItems.add("At least one service offering");
        if (stats.upcomingSlots() == 0) missingProfileItems.add("Availability");
        model.addAttribute("me", me);
        model.addAttribute("ui", roleVisibilityService.forUsername(username));
        model.addAttribute("page", selectedPage);
        model.addAttribute("providerProfile", profile);
        model.addAttribute("providerStats", stats);
        model.addAttribute("missingProfileItems", missingProfileItems);
        model.addAttribute("profileComplete", missingProfileItems.isEmpty());
        model.addAttribute("serviceModes", ServiceMode.values());
        model.addAttribute("independentCategories",
                List.of(ServiceCategory.COUNSELLING_COMFORTING, ServiceCategory.PASTORAL));
        return "dashboard/provider-dashboard";
    }

    @GetMapping("/verify")
    public String verifyPage(@RequestParam Long challengeId, Model model, RedirectAttributes redirectAttributes) {
        if (!identityService.isVerificationEnabled()) {
            redirectAttributes.addFlashAttribute("success", "auth.login.verification_disabled");
            redirectAttributes.addFlashAttribute("localizedSuccess", true);
            return "redirect:/login";
        }
        model.addAttribute("challengeId", challengeId);
        return "auth/verify";
    }

    @PostMapping("/register/seeker")
    public String registerSeeker(@Valid @ModelAttribute("seeker") RegisterSeekerRequest request,
                                 BindingResult bindingResult,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("org.springframework.validation.BindingResult.seeker", bindingResult);
            redirectAttributes.addFlashAttribute("seeker", request);
            redirectAttributes.addFlashAttribute("error", "Please correct the highlighted fields.");
            return "redirect:/register";
        }
        try {
            AuthRegistrationResponse registration = seekerRegistrationService.registerSeeker(request);
            if (registration.challengeId() == null) {
                redirectAttributes.addFlashAttribute("success", "auth.register.success_unverified");
                redirectAttributes.addFlashAttribute("localizedSuccess", true);
                return "redirect:/login";
            }
            redirectAttributes.addFlashAttribute("success",
                    "Enter the verification code sent to your registered phone.");
            return "redirect:/verify?challengeId=" + registration.challengeId();
        } catch (IdentityNotificationException ex) {
            redirectAttributes.addFlashAttribute("error", "auth.delivery_unavailable");
            redirectAttributes.addFlashAttribute("localizedError", true);
            redirectAttributes.addFlashAttribute("seeker", request);
            return "redirect:/register";
        } catch (RateLimitExceededException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            redirectAttributes.addFlashAttribute("seeker", request);
            return "redirect:/register";
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            redirectAttributes.addFlashAttribute("seeker", request);
            return "redirect:/register";
        }
    }

    @PostMapping("/verify")
    public String verifyAccount(@RequestParam Long challengeId,
                                @RequestParam String code,
                                RedirectAttributes redirectAttributes) {
        try {
            identityService.verifyChallenge(challengeId, code);
            redirectAttributes.addFlashAttribute("success",
                    "Your phone number is verified. You can now log in.");
            return "redirect:/login";
        } catch (InvalidIdentityTokenException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/verify?challengeId=" + challengeId;
        }
    }

    @PostMapping("/verify/resend")
    public String resendVerification(@RequestParam Long challengeId,
                                     RedirectAttributes redirectAttributes) {
        try {
            identityService.resendCode(challengeId);
            redirectAttributes.addFlashAttribute("success", "A new verification code was sent.");
        } catch (IdentityNotificationException | RateLimitExceededException ex) {
            redirectAttributes.addFlashAttribute("error",
                    "Unable to resend the verification code. Please try again later.");
        } catch (InvalidIdentityTokenException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/verify?challengeId=" + challengeId;
    }

    @GetMapping("/login")
    public String login() {
        return "auth/login";
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        String username = authentication.getName();
        var me = profileService.me(username);
        if (me.accountType() == null || me.accountType() == AccountType.GUEST) {
            return "redirect:/";
        }
        if (me.accountType() == AccountType.MAIN_ADMIN) {
            return "redirect:/dashboard/admin";
        }
        if (me.accountType() == AccountType.INDEPENDENT_PROVIDER) {
            return "redirect:/dashboard/provider";
        }
        if (!accessService.usableMemberships(currentUserService.require(username)).isEmpty()) {
            return "redirect:/dashboard/institution";
        }
        RoleVisibilityView ui = roleVisibilityService.forUsername(username);
        model.addAttribute("me", me);
        model.addAttribute("ui", ui);
        model.addAttribute("page", "overview");
        model.addAttribute("role", me.accountType().name());
        model.addAttribute("accountActive", currentUserService.require(username).isActive());
        model.addAttribute("notifications", notificationService.listMine(username));
        model.addAttribute("unreadCount", notificationService.unreadCount(username));
        model.addAttribute("decidableBookingIds", bookingService.decidableBookingIds(username));
        model.addAttribute("bookingActionOnly", false);
        model.addAttribute("bookingActions", List.of());
        model.addAttribute("cancellableBookingIds", List.of());
        List<InstitutionMembership> usableMemberships =
                accessService.usableMemberships(currentUserService.require(username));
        if (!usableMemberships.isEmpty()) {
            InstitutionMembership membership = usableMemberships.get(0);
            Long institutionId = membership.getInstitution().getId();
            model.addAttribute("institutionName", membership.getInstitution().getName());
            boolean primaryManager = accessService.isOwnerManager(institutionId,
                    currentUserService.require(username));
            model.addAttribute("institutionId", institutionId);
            model.addAttribute("isPrimaryManager", primaryManager);
            if (primaryManager) {
                model.addAttribute("institutionManagers",
                        staffService.listManagers(institutionId, username).stream()
                                .filter(manager -> !manager.id().equals(me.id()))
                                .toList());
            }
        }

        switch (me.accountType()) {
            case SEEKER -> model.addAttribute("bookings", bookingService.myBookings(username));
            case INDEPENDENT_PROVIDER -> model.addAttribute("bookings", bookingService.providerBookings(username));
            case MAIN_ADMIN -> throw new IllegalStateException("Main Admin dashboard should be routed separately");
            case CENTER_MANAGER, APPOINTMENT_OFFICER -> {
                // Only query bookings when the institution role grants appointment view.
                model.addAttribute("bookings", ui.hasPermission(InstitutionPermission.BOOKING_VIEW.name())
                        ? bookingService.institutionBookings(username)
                        : List.of());
            }
            default -> model.addAttribute("bookings", List.of());
        }

        if (ui.institutionProviders()) {
            Map<Long, ManagedProviderView> visibleProviders = new LinkedHashMap<>();
            for (InstitutionMembership membership : accessService.usableMemberships(currentUserService.require(username))) {
                boolean mayList = accessService.permissions(membership).stream()
                        .anyMatch(InstitutionAccessService.PROVIDER_LIST_PERMISSIONS::contains);
                if (mayList) {
                    providerManagementService.listInstitutionProviders(
                                    membership.getInstitution().getId(), username)
                            .forEach(provider -> visibleProviders.putIfAbsent(provider.id(), provider));
                }
            }
            model.addAttribute("institutionProviders", List.copyOf(visibleProviders.values()));
        }
        return "dashboard/index";
    }

    @GetMapping("/dashboard/{page:appointments|notifications|account}")
    public String personalDashboardPage(@org.springframework.web.bind.annotation.PathVariable String page,
                                        Authentication authentication, Model model) {
        String username = authentication.getName();
        var me = profileService.me(username);
        RoleVisibilityView ui = roleVisibilityService.forUsername(username);
        if (me.accountType() == AccountType.MAIN_ADMIN || me.accountType() == AccountType.GUEST) {
            throw new ForbiddenException("Personal dashboard page is unavailable for this account");
        }
        if ("appointments".equals(page) && me.accountType() != AccountType.SEEKER) {
            throw new ForbiddenException("Seeker appointment access is required");
        }
        model.addAttribute("me", me);
        model.addAttribute("ui", ui);
        model.addAttribute("page", page);
        model.addAttribute("accountActive", currentUserService.require(username).isActive());
        model.addAttribute("notifications", notificationService.listMine(username));
        model.addAttribute("unreadCount", notificationService.unreadCount(username));
        if (me.accountType() == AccountType.INDEPENDENT_PROVIDER && "account".equals(page)) {
            model.addAttribute("ownProviderProfile", providerManagementService.getOwnProviderProfile(username));
        }
        List<InstitutionMembership> memberships = accessService.usableMemberships(currentUserService.require(username));
        if (!memberships.isEmpty()) {
            InstitutionMembership membership = memberships.get(0);
            model.addAttribute("activeInstitutionRoleLabel", membership.getRole().getName());
            model.addAttribute("activeInstitutionPermissionLabels", accessService.permissions(membership).stream()
                    .map(InstitutionPermission::getLabel).toList());
        }
        if ("appointments".equals(page)) {
            model.addAttribute("bookings", bookingService.myBookings(username));
        }
        if (me.accountType() == AccountType.INDEPENDENT_PROVIDER) {
            if ("account".equals(page)) {
                return "dashboard/provider-account";
            }
            if ("notifications".equals(page)) {
                return "dashboard/provider-notifications";
            }
        }
        return "dashboard/index";
    }

    @GetMapping({"/dashboard/institution", "/dashboard/institution/{page}"})
    public String institutionManagement(Authentication authentication, Model model,
                                        @org.springframework.web.bind.annotation.PathVariable(required = false) String page) {
        String username = authentication.getName();
        var me = profileService.me(username);
        RoleVisibilityView ui = roleVisibilityService.forUsername(username);
        List<InstitutionMembership> memberships =
                accessService.usableMemberships(currentUserService.require(username));
        if (me.accountType() == AccountType.MAIN_ADMIN || memberships.isEmpty()) {
            return "redirect:/dashboard";
        }

        InstitutionMembership membership = memberships.get(0);
        var institution = membership.getInstitution();
        Long institutionId = institution.getId();
        Set<InstitutionPermission> membershipPermissions = accessService.permissions(membership);
        boolean canManageProfile = membershipPermissions.contains(InstitutionPermission.INSTITUTION_PROFILE_MANAGE);
        boolean canManageStaff = membershipPermissions.contains(InstitutionPermission.STAFF_MANAGE);
        boolean canManageRoles = membershipPermissions.contains(InstitutionPermission.ROLE_MANAGE);
        boolean canViewProviders = membershipPermissions.stream()
                .anyMatch(InstitutionAccessService.PROVIDER_LIST_PERMISSIONS::contains);
        boolean canCreateEditProviders = membershipPermissions.contains(InstitutionPermission.PROVIDER_MANAGE);
        boolean canVerifyProviders = membershipPermissions.contains(InstitutionPermission.PROVIDER_VERIFY);
        boolean canManageSchedules = membershipPermissions.contains(InstitutionPermission.SCHEDULE_MANAGE_ALL)
                || membershipPermissions.contains(InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED);
        boolean canViewBookings = membershipPermissions.contains(InstitutionPermission.BOOKING_VIEW);
        boolean canViewReports = membershipPermissions.contains(InstitutionPermission.REPORT_VIEW);
        boolean canExportReports = membershipPermissions.contains(InstitutionPermission.REPORT_EXPORT);
        boolean canViewAudit = membershipPermissions.contains(InstitutionPermission.AUDIT_VIEW);
        boolean canDecideBookings = membershipPermissions.contains(InstitutionPermission.BOOKING_DECIDE);
        boolean canCancelBookings = membershipPermissions.contains(InstitutionPermission.BOOKING_CANCEL);
        boolean canManageAppointments = canDecideBookings || canCancelBookings;

        String selectedPage = page == null ? "overview" : page;
        boolean permittedPage = switch (selectedPage) {
            case "overview" -> true;
            case "profile" -> canManageProfile;
            case "staff" -> canManageStaff;
            case "roles" -> canManageRoles;
            case "providers" -> canViewProviders || canCreateEditProviders
                    || canVerifyProviders;
            case "services" -> canCreateEditProviders;
            case "working-schedule", "availability", "unavailable" -> canManageSchedules && canViewProviders;
            case "appointments" -> canViewBookings || canManageAppointments;
            case "reports" -> canViewReports || canExportReports;
            case "audit" -> canViewAudit;
            default -> false;
        };
        if (!permittedPage) {
            if (!List.of("overview", "profile", "staff", "roles", "providers", "services",
                    "working-schedule", "availability", "unavailable", "appointments", "reports", "audit").contains(selectedPage)) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND);
            }
            throw new ForbiddenException("Institution page permission is required");
        }

        model.addAttribute("me", me);
        model.addAttribute("ui", ui);
        model.addAttribute("page", selectedPage);
        model.addAttribute("institutionId", institutionId);
        model.addAttribute("institutionName", institution.getName());
        model.addAttribute("activeInstitutionRoleLabel", membership.getRole().getName());
        model.addAttribute("institutionDetails", new com.example.conversationHub.web.dto.InstitutionView(
                institution.getId(),
                institution.getName(),
                institution.getType(),
                institution.getLocation(),
                institution.getCountry(),
                institution.getRegion(),
                institution.getStatus(),
                null,
                institution.getContactPhone(),
                institution.getContactEmail(),
                institution.getContactAddress()));
        model.addAttribute("institutionTypes", InstitutionType.values());
        model.addAttribute("languages", LanguageCode.values());
        model.addAttribute("serviceModes", ServiceMode.values());
        model.addAttribute("canManageProfile", canManageProfile);
        model.addAttribute("canManageStaff", canManageStaff);
        model.addAttribute("canManageRoles", canManageRoles);
        model.addAttribute("canViewProviders", canViewProviders);
        model.addAttribute("canManageProviders", canCreateEditProviders);
        model.addAttribute("canVerifyProviders", canVerifyProviders);
        model.addAttribute("canManageSchedules", canManageSchedules);
        model.addAttribute("canViewBookings", canViewBookings);
        model.addAttribute("canManageAppointments", canManageAppointments);
        model.addAttribute("canDecideBookings", canDecideBookings);
        model.addAttribute("canCancelBookings", canCancelBookings);
        model.addAttribute("canViewReports", canViewReports);
        model.addAttribute("canExportReports", canExportReports);
        model.addAttribute("canViewAudit", canViewAudit);
        if (canCreateEditProviders) {
            model.addAttribute("institutionalServices",
                    serviceCatalogService.listAssignable(institutionId, username));
            model.addAttribute("institutionServiceCategories",
                    serviceCatalogService.categories(institutionId, username));
        }
        if ("services".equals(selectedPage)) {
            model.addAttribute("institutionOwnedServices",
                    serviceCatalogService.list(institutionId, username));
        }
        if (canViewReports) {
            model.addAttribute("institutionStats",
                    reportingService.institutionStats(institutionId, username));
        }
        model.addAttribute("isPrimaryManager",
                accessService.isOwnerManager(institutionId, currentUserService.require(username)));
        if (canManageStaff) {
            model.addAttribute("institutionManagers",
                    staffService.listManagers(institutionId, username).stream()
                            .filter(manager -> !manager.id().equals(me.id()))
                            .toList());
        }
        if (canViewProviders) {
            model.addAttribute("institutionProviders",
                    providerManagementService.listInstitutionProviders(institutionId, username));
        }
        return "dashboard/institution-management";
    }

    @PostMapping("/dashboard/institutions/{institutionId}/primary-manager")
    public String transferPrimaryManager(@PathVariable Long institutionId,
                                         @RequestParam Long targetUserId,
                                         Authentication authentication,
                                         RedirectAttributes redirectAttributes) throws IllegalArgumentException {
        try {
            institutionService.transferPrimaryManager(
                    institutionId, targetUserId, authentication.getName());
            redirectAttributes.addFlashAttribute("success",
                    "Primary Institution Manager authority transferred.");
        } catch (IllegalArgumentException | IllegalStateException | ForbiddenException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/book/{providerId}")
    public String book(@PathVariable Long providerId,
                       @RequestParam(required = false) Long institution,
                       @RequestParam(required = false) Long offering,
                       Authentication authentication, Model model, RedirectAttributes ra) {
        var me = profileService.me(authentication.getName());
        if (me.accountType() != AccountType.SEEKER) {
            ra.addFlashAttribute("error", "Only seeker accounts can request appointments.");
            return "redirect:/dashboard";
        }
        try {
            var provider = catalogService.getProviderDetail(providerId, institution);
            model.addAttribute("providerId", providerId);
            model.addAttribute("provider", provider);
            model.addAttribute("offerings", provider.offerings());
            model.addAttribute("slots", catalogService.listAvailableSlots(providerId, institution));
            model.addAttribute("institutionContextId", institution);
        } catch (IllegalArgumentException ex) {
            return "redirect:/providers";
        }
        model.addAttribute("booking", new CreateBookingRequest(providerId, null, offering, "", false, "", ""));
        return "pages/booking";
    }

    @PostMapping("/book")
    public String submitBooking(Authentication authentication,
                                @Valid @ModelAttribute("booking") CreateBookingRequest request,
                                BindingResult bindingResult,
                                @RequestParam(required = false) Long institution,
                                RedirectAttributes redirectAttributes) {
        var me = profileService.me(authentication.getName());
        if (me.accountType() != AccountType.SEEKER) {
            redirectAttributes.addFlashAttribute("error", "Only seeker accounts can request appointments.");
            return "redirect:/dashboard";
        }
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("error", "Please check the booking details.");
            return "redirect:/book/" + request.providerId() + bookingQuery(institution, request.offeringId());
        }
        try {
            bookingService.requestBooking(authentication.getName(), request);
            redirectAttributes.addFlashAttribute("success", "Booking request submitted.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/book/" + request.providerId() + bookingQuery(institution, request.offeringId());
        }
        return "redirect:/dashboard";
    }

    private String bookingQuery(Long institution, Long offering) {
        List<String> parameters = new java.util.ArrayList<>();
        if (institution != null) parameters.add("institution=" + institution);
        if (offering != null) parameters.add("offering=" + offering);
        return parameters.isEmpty() ? "" : "?" + String.join("&", parameters);
    }

    @PostMapping("/dashboard/bookings/{id}/approve")
    public String approveBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            if (!bookingService.decidableBookingIds(auth.getName()).contains(id)) {
                ra.addFlashAttribute("error", "You are not authorized to approve bookings.");
                return "redirect:/dashboard";
            }
            bookingService.approve(id, auth.getName(), null);
            ra.addFlashAttribute("success", "Booking approved.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/reject")
    public String rejectBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            if (!bookingService.decidableBookingIds(auth.getName()).contains(id)) {
                ra.addFlashAttribute("error", "You are not authorized to reject bookings.");
                return "redirect:/dashboard";
            }
            bookingService.reject(id, auth.getName(), null);
            ra.addFlashAttribute("success", "Booking rejected.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/cancel")
    public String cancelBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.SEEKER) {
                ra.addFlashAttribute("error", "Only seekers can cancel their own booking requests here.");
                return "redirect:/dashboard";
            }
            bookingService.cancelBySeeker(id, auth.getName(), null);
            ra.addFlashAttribute("success", "Booking cancelled.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/complete")
    public String completeBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            if (!bookingService.decidableBookingIds(auth.getName()).contains(id)) {
                ra.addFlashAttribute("error", "You are not authorized to complete bookings.");
                return "redirect:/dashboard";
            }
            bookingService.complete(id, auth.getName());
            ra.addFlashAttribute("success", "Booking completed.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard/admin")
    public String adminDashboard(Authentication authentication, Model model) {
        String username = authentication.getName();
        addAdminLayout(username, model);
        model.addAttribute("platformStats", reportingService.platformStats(username));
        model.addAttribute("auditLogs", adminQueryService.recentAuditLogs(username));
        return "admin/dashboard";
    }

    @GetMapping("/dashboard/admin/settings")
    public String adminSettings(Authentication authentication, Model model) {
        if (profileService.me(authentication.getName()).accountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        addAdminLayout(authentication.getName(), model);
        return "admin/settings";
    }

    @GetMapping("/dashboard/admin/institutions")
    public String adminInstitutions(Authentication authentication, Model model,
                                    HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        String username = authentication.getName();
        addAdminLayout(username, model);
        model.addAttribute("institutions", institutionService.listAllForAdmin(username));
        return "admin/institutions";
    }

    @GetMapping("/dashboard/admin/institutions/{id}/history")
    public String adminInstitutionHistory(@PathVariable Long id, Authentication authentication, Model model) {
        String username = authentication.getName();
        addAdminLayout(username, model);
        var institution = institutionService.listAllForAdmin(username).stream()
                .filter(item -> item.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        model.addAttribute("institutionName", institution.name());
        model.addAttribute("history", institutionService.decisionHistory(id, username));
        return "admin/institution-history";
    }

    @GetMapping("/dashboard/admin/providers")
    public String adminProviders(Authentication authentication, Model model) {
        String username = authentication.getName();
        addAdminLayout(username, model);
        model.addAttribute("platformStats", reportingService.platformStats(username));
        model.addAttribute("providerStats", providerManagementService.independentProviderAggregates(username));
        return "admin/providers";
    }

    @GetMapping("/dashboard/admin/users")
    public String adminUsers(@RequestParam(required = false) AccountType accountType,
                             Authentication authentication, Model model) {
        String username = authentication.getName();
        addAdminLayout(username, model);
        model.addAttribute("users", userAdminService.listUsers(username, accountType));
        model.addAttribute("accountTypes", new AccountType[]{
                AccountType.MAIN_ADMIN,
                AccountType.CENTER_MANAGER,
                AccountType.APPOINTMENT_OFFICER,
                AccountType.GUEST
        });
        model.addAttribute("selectedAccountType", accountType);
        model.addAttribute("deletionRequests", userAdminService.listDeletionRequests(username));
        model.addAttribute("currentUserId", currentUserService.require(username).getId());
        return "admin/users";
    }

    @GetMapping("/dashboard/admin/reports")
    public String adminReports(Authentication authentication, Model model) {
        String username = authentication.getName();
        addAdminLayout(username, model);
        model.addAttribute("platformStats", reportingService.platformStats(username));
        return "admin/reports";
    }

    @GetMapping("/dashboard/admin/audit-logs")
    public String adminAuditLogs(Authentication authentication, Model model) {
        String username = authentication.getName();
        addAdminLayout(username, model);
        model.addAttribute("auditLogs", adminQueryService.recentAuditLogs(username));
        return "admin/audit-logs";
    }

    private void addAdminLayout(String username, Model model) {
        model.addAttribute("me", profileService.me(username));
        model.addAttribute("ui", roleVisibilityService.forUsername(username));
    }

    @PostMapping("/dashboard/admin/institutions/{id}/status")
    public String changeInstitutionStatus(@PathVariable Long id,
                                          @RequestParam InstitutionStatus status,
                                          @RequestParam(required = false) String reason,
                                          Authentication auth, RedirectAttributes ra) {
        try {
            institutionService.changeStatus(id, status, auth.getName(), reason);
            ra.addFlashAttribute("success", "Institution status updated.");
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/institutions";
    }

    @PostMapping("/dashboard/admin/providers/{id}/lifecycle")
    public String changeIndependentProviderLifecycle(@PathVariable Long id,
                                                     @RequestParam ProviderLifecycleStatus status,
                                                     @RequestParam String reason,
                                                     Authentication auth, RedirectAttributes ra) {
        try {
            providerManagementService.changeIndependentProviderLifecycle(
                    id, status, reason, auth.getName());
            ra.addFlashAttribute("success", "Provider status updated.");
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/providers";
    }

    @PostMapping("/dashboard/admin/users/{id}/active")
    public String setUserActive(@PathVariable Long id, @RequestParam boolean active,
                                Authentication auth, RedirectAttributes ra) {
        try {
            userAdminService.setActive(id, active, auth.getName());
            ra.addFlashAttribute("success", "Account status updated.");
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/users";
    }

    @PostMapping("/dashboard/admin/users/{id}/deletion")
    public String deleteAdminUser(@PathVariable Long id,
                                  @RequestParam AdminDeletionType deletionType,
                                  @RequestParam String reason,
                                  Authentication auth, RedirectAttributes ra) {
        try {
            String message = adminEntityDeletionService.deleteUser(id,
                    new AdminEntityDeletionRequest(deletionType, reason), auth.getName());
            ra.addFlashAttribute("success", message);
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/users";
    }

    @PostMapping("/dashboard/admin/institutions/{id}/deletion")
    public String deleteAdminInstitution(@PathVariable Long id,
                                         @RequestParam AdminDeletionType deletionType,
                                         @RequestParam String reason,
                                         Authentication auth, RedirectAttributes ra) {
        try {
            String message = adminEntityDeletionService.deleteInstitution(id,
                    new AdminEntityDeletionRequest(deletionType, reason), auth.getName());
            ra.addFlashAttribute("success", message);
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/institutions";
    }

    @PostMapping("/dashboard/admin/providers/{id}/deletion")
    public String deleteAdminProvider(@PathVariable Long id,
                                      @RequestParam AdminDeletionType deletionType,
                                      @RequestParam String reason,
                                      Authentication auth, RedirectAttributes ra) {
        try {
            String message = adminEntityDeletionService.deleteProvider(id,
                    new AdminEntityDeletionRequest(deletionType, reason), auth.getName());
            ra.addFlashAttribute("success", message);
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/providers";
    }

    @PostMapping("/dashboard/admin/users/{id}/role")
    public String changeUserAccountType(@PathVariable Long id, @RequestParam AccountType accountType,
                                        Authentication auth, RedirectAttributes ra) {
        try {
            userAdminService.assignRole(id, accountType, accountType.name(), auth.getName());
            ra.addFlashAttribute("success", "Account type updated.");
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/users";
    }

    @PostMapping("/dashboard/admin/users/deletion-requests/{id}/approve")
    public String approveDeletionRequest(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            userAdminService.approveDeletionRequest(id, auth.getName());
            ra.addFlashAttribute("success", "Account anonymised.");
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/users";
    }

    @PostMapping("/dashboard/admin/users/deletion-requests/{id}/reject")
    public String rejectDeletionRequest(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            userAdminService.rejectDeletionRequest(id, auth.getName());
            ra.addFlashAttribute("success", "Deletion request rejected.");
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard/admin/users";
    }

    @GetMapping("/dashboard/admin/institutions/new")
    public String newInstitutionForm(Authentication auth, Model model, RedirectAttributes ra) {
        var me = profileService.me(auth.getName());
        if (me.accountType() != AccountType.MAIN_ADMIN) {
            ra.addFlashAttribute("error", "Only main administrators can register institutions.");
            return "redirect:/dashboard";
        }
        addAdminLayout(auth.getName(), model);
        model.addAttribute("institutionTypes", InstitutionType.values());
        model.addAttribute("serviceCategories", ServiceCategory.values());
        model.addAttribute("languages", LanguageCode.values());
        return "admin/register-institution";
    }

    @PostMapping("/dashboard/admin/institutions/register")
    public String registerInstitutionByAdmin(Authentication auth, RedirectAttributes ra,
                                             @RequestParam(required = false) String institutionName,
                                             @RequestParam(required = false) InstitutionType institutionType,
                                             @RequestParam(required = false) String institutionLocation,
                                             @RequestParam(required = false) String institutionCountry,
                                             @RequestParam(required = false) String institutionRegion,
                                             @RequestParam(required = false) String institutionContactPhone,
                                             @RequestParam(required = false) String institutionContactEmail,
                                             @RequestParam(required = false) String institutionContactAddress,
                                             @RequestParam(required = false) List<ServiceCategory> serviceCategories,
                                             @RequestParam(required = false) String managerName,
                                             @RequestParam(required = false) String managerPhone,
                                             @RequestParam(required = false) String managerEmail,
                                             @RequestParam(required = false) LanguageCode languageCode,
                                             Model model, HttpServletResponse response) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can register institutions.");
                return "redirect:/dashboard";
            }
            RegisterInstitutionRequest request = new RegisterInstitutionRequest(
                    new InstitutionRequest(institutionName, institutionType, institutionLocation,
                            institutionCountry, institutionRegion, institutionContactPhone,
                            institutionContactEmail, institutionContactAddress,
                            serviceCategories == null ? java.util.Set.of() : java.util.Set.copyOf(serviceCategories)),
                    managerName, managerPhone, managerEmail, languageCode
            );
            addAdminLayout(auth.getName(), model);
            var registration = institutionService.registerInstitutionWithTemporaryCredential(
                    request, auth.getName());
            response.setHeader("Cache-Control", "no-store");
            ra.addFlashAttribute("institutionRegistration", registration);
            return "redirect:/dashboard/admin/institutions/registration-success";
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/dashboard/admin/institutions/new";
        }
    }

    @GetMapping("/dashboard/admin/institutions/registration-success")
    public String institutionRegistrationSuccess(Authentication auth, Model model,
                                                 RedirectAttributes ra, HttpServletResponse response) {
        if (profileService.me(auth.getName()).accountType() != AccountType.MAIN_ADMIN) {
            return "redirect:/dashboard";
        }
        if (!(model.getAttribute("institutionRegistration") instanceof
                com.example.conversationHub.web.dto.InstitutionRegistrationResult)) {
            return "redirect:/dashboard/admin/institutions/new";
        }
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        addAdminLayout(auth.getName(), model);
        return "admin/institution-registration-success";
    }

    @GetMapping("/dashboard/admin/providers/independent/new")
    public String newIndependentProviderForm(Authentication auth, Model model, RedirectAttributes ra) {
        var me = profileService.me(auth.getName());
        if (me.accountType() != AccountType.MAIN_ADMIN) {
            ra.addFlashAttribute("error", "Only main administrators can register providers.");
            return "redirect:/dashboard";
        }
        addAdminLayout(auth.getName(), model);
        return "admin/register-independent-provider";
    }

    @PostMapping("/dashboard/admin/providers/independent/register")
    public String registerIndependentProviderByAdmin(Authentication auth, RedirectAttributes ra,
                                                     @RequestParam String name,
                                                     @RequestParam String phone,
                                                     @RequestParam(required = false) String email,
                                                     @RequestParam LanguageCode languageCode,
                                                     HttpServletResponse response,
                                                     Model model) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can register providers.");
                return "redirect:/dashboard";
            }
            var result = providerManagementService.registerIndependentProviderByAdmin(
                    new AdminIndependentProviderRegistrationRequest(name, phone, email, languageCode),
                    auth.getName());
            response.setHeader("Cache-Control", "no-store");
            ra.addFlashAttribute("providerRegistration", result);
            return "redirect:/dashboard/admin/providers/independent/registration-success";
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/dashboard/admin/providers/independent/new";
        }
    }

    @GetMapping("/dashboard/admin/providers/independent/registration-success")
    public String independentProviderRegistrationSuccess(Authentication auth, Model model,
                                                         RedirectAttributes ra, HttpServletResponse response) {
        if (profileService.me(auth.getName()).accountType() != AccountType.MAIN_ADMIN) {
            return "redirect:/dashboard";
        }
        if (!(model.getAttribute("providerRegistration") instanceof
                com.example.conversationHub.web.dto.ProviderRegistrationResult)) {
            return "redirect:/dashboard/admin/providers/independent/new";
        }
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        addAdminLayout(auth.getName(), model);
        return "admin/provider-registration-success";
    }
}
