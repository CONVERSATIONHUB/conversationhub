package com.example.conversationHub.web.controller;

import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AdminQueryService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.NotificationService;
import com.example.conversationHub.service.ProfileService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.PublicCatalogService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import jakarta.servlet.http.HttpSession;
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
import java.time.format.DateTimeParseException;
import java.util.Locale;

@Controller
public class PageController {

    private final PublicCatalogService catalogService;
    private final BookingService bookingService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final InstitutionService institutionService;
    private final ProviderManagementService providerManagementService;
    private final AdminQueryService adminQueryService;
    private final SeekerRegistrationService seekerRegistrationService;
    private final ServiceRepository serviceRepository;
    private final InstitutionRepository institutionRepository;

    public PageController(PublicCatalogService catalogService,
                          BookingService bookingService,
                          ProfileService profileService,
                          NotificationService notificationService,
                          InstitutionService institutionService,
                          ProviderManagementService providerManagementService,
                          AdminQueryService adminQueryService,
                          SeekerRegistrationService seekerRegistrationService,
                          ServiceRepository serviceRepository,
                          InstitutionRepository institutionRepository) {
        this.catalogService = catalogService;
        this.bookingService = bookingService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.institutionService = institutionService;
        this.providerManagementService = providerManagementService;
        this.adminQueryService = adminQueryService;
        this.seekerRegistrationService = seekerRegistrationService;
        this.serviceRepository = serviceRepository;
        this.institutionRepository = institutionRepository;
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
        String selectedSort = "name".equals(sort) || "availability".equals(sort) ? sort : "relevance";

        var results = catalogService.search(q, selectedCategory, institutionId, location, specialization,
                null, null, null, selectedAvailability, selectedSort);

        model.addAttribute("providers", results.providers());
        model.addAttribute("institutions", catalogService.listApprovedInstitutions());
        model.addAttribute("categories", ServiceCategory.values());
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("category", category == null ? "" : category);
        model.addAttribute("specialization", specialization == null ? "" : specialization);
        model.addAttribute("institution", institution == null ? "" : institution);
        model.addAttribute("location", location == null ? "" : location);
        model.addAttribute("availability", selectedAvailability);
        model.addAttribute("sort", selectedSort);
        return "pages/providers";
    }

    @GetMapping("/category/{category}/institutions")
    public String institutionsByCategory(@PathVariable String category, Model model) {
        try {
            ServiceCategory selected = ServiceCategory.valueOf(category.toUpperCase(Locale.ROOT));
            model.addAttribute("category", selected);
            var matches = catalogService.search("", selected, null, "", "", null, null, null, "", "name");
            model.addAttribute("institutions", matches.institutions());
            model.addAttribute("directoryProviders", matches.providers());
            return "pages/institutions";
        } catch (IllegalArgumentException ex) {
            return "redirect:/services";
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
    public String providerProfile(@PathVariable Long providerId, Model model) {
        try {
            var provider = catalogService.getProviderDetail(providerId);
            model.addAttribute("provider", provider);
            var directoryEntry = catalogService.listVerifiedProviders().stream()
                    .filter(p -> providerId.equals(p.id()))
                    .findFirst()
                    .orElse(new com.example.conversationHub.web.dto.ProviderView(
                            providerId, provider.name(), provider.specialisation(), null, null,
                            provider.responseDeadlineHours(), provider.cancellationRule(),
                            provider.serviceType(), provider.affiliation(), provider.location(),
                            provider.serviceCharge(), provider.mode(), provider.availableSlots(),
                            provider.hasAvailableSlots()));
            model.addAttribute("providerDirectoryEntry", directoryEntry);
            model.addAttribute("providerHasAvailability", provider.hasAvailableSlots());
            return "pages/provider-profile";
        } catch (Exception ex) {
            return "redirect:/providers";
        }
    }

    @GetMapping("/appointment/request/{providerId}")
    public String appointmentRequestPrompt(@PathVariable Long providerId,
                                           Authentication authentication,
                                           HttpSession session,
                                           Model model) {
        try {
            var provider = catalogService.getProviderDetail(providerId);
            if (authentication != null && authentication.isAuthenticated()
                    && !"anonymousUser".equals(authentication.getPrincipal())) {
                return "redirect:/book/" + providerId;
            }
            session.setAttribute("conversationHubAppointmentTarget", "/book/" + providerId);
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
        String selectedSort = "name".equals(sort) || "availability".equals(sort) ? sort : "relevance";

        var results = catalogService.search(q, selectedCategory, selectedInstitution, location, specialization,
                selectedDate, selectedTimeFrom, selectedTimeTo, selectedAvailability, selectedSort);

        model.addAttribute("q", q);
        model.addAttribute("category", category == null ? "" : category);
        model.addAttribute("availability", selectedAvailability);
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
            seekerRegistrationService.registerSeeker(request);
            redirectAttributes.addFlashAttribute("success", "Account created. You can now log in.");
            return "redirect:/login";
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            redirectAttributes.addFlashAttribute("seeker", request);
            return "redirect:/register";
        }
    }

    @GetMapping("/login")
    public String login() {
        return "auth/login";
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        var me = profileService.me(authentication.getName());
        if (me.accountType() == null || me.accountType() == AccountType.GUEST) {
            return "redirect:/";
        }
        model.addAttribute("me", me);
        model.addAttribute("role", me.accountType().name());
        model.addAttribute("notifications", notificationService.listMine(authentication.getName()));
        model.addAttribute("unreadCount", notificationService.unreadCount(authentication.getName()));

        switch (me.accountType()) {
            case SEEKER -> model.addAttribute("bookings", bookingService.myBookings(authentication.getName()));
            case INDEPENDENT_PROVIDER, INSTITUTIONAL_PROVIDER ->
                    model.addAttribute("bookings", bookingService.providerBookings(authentication.getName()));
            case CENTER_MANAGER, APPOINTMENT_OFFICER -> {
                model.addAttribute("bookings", bookingService.institutionBookings(authentication.getName()));
                if (me.institutionId() != null) {
                    try {
                        model.addAttribute("institutionProviders",
                                providerManagementService.listInstitutionProviders(me.institutionId(), authentication.getName()));
                    } catch (Exception ignored) {
                        // Keep dashboard usable even if role-specific data is unavailable.
                    }
                }
            }
            case MAIN_ADMIN -> {
                model.addAttribute("pendingInstitutions", institutionService.listPending());
                model.addAttribute("pendingProviders", providerManagementService.listPendingIndependentProviders(authentication.getName()));
                model.addAttribute("bookings", adminQueryService.allBookings(authentication.getName()));
                model.addAttribute("auditLogs", adminQueryService.recentAuditLogs(authentication.getName()));
                model.addAttribute("allInstitutions", institutionRepository.findAll());
            }
            default -> model.addAttribute("bookings", java.util.List.of());
        }
        return "dashboard/index";
    }

    @GetMapping("/book/{providerId}")
    public String book(@PathVariable Long providerId, Authentication authentication, Model model, RedirectAttributes ra) {
        var me = profileService.me(authentication.getName());
        if (me.accountType() != AccountType.SEEKER) {
            ra.addFlashAttribute("error", "Only seeker accounts can request appointments.");
            return "redirect:/dashboard";
        }
        model.addAttribute("providerId", providerId);
        model.addAttribute("slots", catalogService.listAvailableSlots(providerId));
        model.addAttribute("booking", new CreateBookingRequest(providerId, null, "", false, "", ""));
        return "pages/booking";
    }

    @PostMapping("/book")
    public String submitBooking(Authentication authentication,
                                @Valid @ModelAttribute("booking") CreateBookingRequest request,
                                BindingResult bindingResult,
                                RedirectAttributes redirectAttributes) {
        var me = profileService.me(authentication.getName());
        if (me.accountType() != AccountType.SEEKER) {
            redirectAttributes.addFlashAttribute("error", "Only seeker accounts can request appointments.");
            return "redirect:/dashboard";
        }
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("error", "Please check the booking details.");
            return "redirect:/book/" + request.providerId();
        }
        try {
            bookingService.requestBooking(authentication.getName(), request);
            redirectAttributes.addFlashAttribute("success", "Booking request submitted.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/book/" + request.providerId();
        }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/approve")
    public String approveBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() == AccountType.SEEKER || me.accountType() == AccountType.GUEST) {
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
            var me = profileService.me(auth.getName());
            if (me.accountType() == AccountType.SEEKER || me.accountType() == AccountType.GUEST) {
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
            var me = profileService.me(auth.getName());
            if (me.accountType() == AccountType.SEEKER || me.accountType() == AccountType.GUEST) {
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

    @PostMapping("/dashboard/admin/institutions/{id}/approve")
    public String approveInstitution(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can approve institutions.");
                return "redirect:/dashboard";
            }
            institutionService.approve(id, auth.getName());
            ra.addFlashAttribute("success", "Institution approved.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/admin/providers/{id}/verify")
    public String verifyIndependentProvider(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can verify providers.");
                return "redirect:/dashboard";
            }
            providerManagementService.verifyIndependentProvider(id, auth.getName());
            ra.addFlashAttribute("success", "Independent provider verified.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard/admin/institutions/new")
    public String newInstitutionForm(Authentication auth, Model model, RedirectAttributes ra) {
        var me = profileService.me(auth.getName());
        if (me.accountType() != AccountType.MAIN_ADMIN) {
            ra.addFlashAttribute("error", "Only main administrators can register institutions.");
            return "redirect:/dashboard";
        }
        model.addAttribute("institutionTypes", InstitutionType.values());
        model.addAttribute("languages", LanguageCode.values());
        return "admin/register-institution";
    }

    @PostMapping("/dashboard/admin/institutions/register")
    public String registerInstitutionByAdmin(Authentication auth, RedirectAttributes ra,
                                             @RequestParam String institutionName,
                                             @RequestParam InstitutionType institutionType,
                                             @RequestParam(required = false) String institutionLocation,
                                             @RequestParam(required = false) String institutionContactPhone,
                                             @RequestParam(required = false) String institutionContactEmail,
                                             @RequestParam(required = false) String institutionContactAddress,
                                             @RequestParam String managerName,
                                             @RequestParam String managerPhone,
                                             @RequestParam(required = false) String managerEmail,
                                             @RequestParam String managerPassword,
                                             @RequestParam LanguageCode languageCode) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can register institutions.");
                return "redirect:/dashboard";
            }
            RegisterInstitutionRequest request = new RegisterInstitutionRequest(
                    new InstitutionRequest(institutionName, institutionType, institutionLocation, institutionContactPhone, institutionContactEmail, institutionContactAddress),
                    managerName, managerPhone, managerEmail, managerPassword, languageCode
            );
            institutionService.registerInstitution(request);
            ra.addFlashAttribute("success", "Institution registered and submitted for approval.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/dashboard/admin/institutions/new";
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard/admin/providers/independent/new")
    public String newIndependentProviderForm(Authentication auth, Model model, RedirectAttributes ra) {
        var me = profileService.me(auth.getName());
        if (me.accountType() != AccountType.MAIN_ADMIN) {
            ra.addFlashAttribute("error", "Only main administrators can register providers.");
            return "redirect:/dashboard";
        }
        model.addAttribute("languages", LanguageCode.values());
        model.addAttribute("serviceModes", ServiceMode.values());
        model.addAttribute("services", serviceRepository.findAll());
        return "admin/register-independent-provider";
    }

    @PostMapping("/dashboard/admin/providers/independent/register")
    public String registerIndependentProviderByAdmin(Authentication auth, RedirectAttributes ra,
                                                     @RequestParam String name,
                                                     @RequestParam String phone,
                                                     @RequestParam(required = false) String email,
                                                     @RequestParam String password,
                                                     @RequestParam LanguageCode languageCode,
                                                     @RequestParam Long serviceId,
                                                     @RequestParam(required = false) String specialisation,
                                                     @RequestParam ServiceMode serviceMode,
                                                     @RequestParam Integer responseDeadlineHours,
                                                     @RequestParam String cancellationRule,
                                                     @RequestParam(required = false) String location,
                                                     @RequestParam(required = false) String identityDetails,
                                                     @RequestParam(required = false) String qualifications,
                                                     @RequestParam(required = false) String documentReference,
                                                     @RequestParam(required = false) Integer minLeadTimeHours,
                                                     @RequestParam(required = false) Integer cancellationCutoffHours,
                                                     @RequestParam(required = false) String noShowRule,
                                                     @RequestParam(required = false) Integer noShowRestrictionHours) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can register providers.");
                return "redirect:/dashboard";
            }
            RegisterIndependentProviderRequest request = new RegisterIndependentProviderRequest(
                    name, phone, email, password, languageCode, serviceId, specialisation, serviceMode,
                    responseDeadlineHours, cancellationRule, location, identityDetails, qualifications,
                    documentReference, minLeadTimeHours, cancellationCutoffHours, noShowRule, noShowRestrictionHours
            );
            providerManagementService.registerIndependentProvider(request);
            ra.addFlashAttribute("success", "Independent provider registered for verification.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/dashboard/admin/providers/independent/new";
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard/admin/institutions/{id}/providers/new")
    public String newInstitutionalProviderForm(@PathVariable Long id, Authentication auth, Model model, RedirectAttributes ra) {
        var me = profileService.me(auth.getName());
        if (me.accountType() != AccountType.MAIN_ADMIN) {
            ra.addFlashAttribute("error", "Only main administrators can register institutional providers.");
            return "redirect:/dashboard";
        }
        model.addAttribute("institutionId", id);
        model.addAttribute("languages", LanguageCode.values());
        model.addAttribute("serviceModes", ServiceMode.values());
        model.addAttribute("services", serviceRepository.findAll());
        return "admin/register-institutional-provider";
    }

    @PostMapping("/dashboard/admin/institutions/{id}/providers/register")
    public String registerInstitutionalProviderByAdmin(@PathVariable Long id, Authentication auth, RedirectAttributes ra,
                                                       @RequestParam String name,
                                                       @RequestParam String phone,
                                                       @RequestParam(required = false) String email,
                                                       @RequestParam String password,
                                                       @RequestParam LanguageCode languageCode,
                                                       @RequestParam Long serviceId,
                                                       @RequestParam(required = false) String specialisation,
                                                       @RequestParam ServiceMode serviceMode,
                                                       @RequestParam Integer responseDeadlineHours,
                                                       @RequestParam String cancellationRule,
                                                       @RequestParam(required = false) String location,
                                                       @RequestParam(required = false) String identityDetails,
                                                       @RequestParam(required = false) String qualifications,
                                                       @RequestParam(required = false) String documentReference,
                                                       @RequestParam(required = false) Integer minLeadTimeHours,
                                                       @RequestParam(required = false) Integer cancellationCutoffHours,
                                                       @RequestParam(required = false) String noShowRule,
                                                       @RequestParam(required = false) Integer noShowRestrictionHours) {
        try {
            var me = profileService.me(auth.getName());
            if (me.accountType() != AccountType.MAIN_ADMIN) {
                ra.addFlashAttribute("error", "Only main administrators can register institutional providers.");
                return "redirect:/dashboard";
            }
            CreateInstitutionalProviderRequest request = new CreateInstitutionalProviderRequest(
                    name, phone, email, password, languageCode, serviceId, specialisation, serviceMode,
                    responseDeadlineHours, cancellationRule, location, identityDetails, qualifications,
                    documentReference, minLeadTimeHours, cancellationCutoffHours, noShowRule, noShowRestrictionHours
            );
            providerManagementService.createInstitutionalProvider(id, auth.getName(), request);
            ra.addFlashAttribute("success", "Institutional provider registered for verification.");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/dashboard/admin/institutions/" + id + "/providers/new";
        }
        return "redirect:/dashboard";
    }
}
