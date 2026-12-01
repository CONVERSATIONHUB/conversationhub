package com.example.conversationHub.web.controller;

import com.example.conversationHub.domain.enums.BookingStatus;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.service.AdminQueryService;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.NotificationService;
import com.example.conversationHub.service.ProfileService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.PublicCatalogService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.StaffService;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.SlotRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpSession;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PageController {

    private final PublicCatalogService catalogService;
    private final ProfileService profileService;
    private final BookingService bookingService;
    private final NotificationService notificationService;
    private final InstitutionService institutionService;
    private final ProviderManagementService providerManagementService;
    private final StaffService staffService;
    private final AvailabilityService availabilityService;
    private final AdminQueryService adminQueryService;
    private final SeekerRegistrationService seekerRegistrationService;

    public PageController(PublicCatalogService catalogService,
                          ProfileService profileService,
                          BookingService bookingService,
                          NotificationService notificationService,
                          InstitutionService institutionService,
                          ProviderManagementService providerManagementService,
                          StaffService staffService,
                          AvailabilityService availabilityService,
                          AdminQueryService adminQueryService,
                          SeekerRegistrationService seekerRegistrationService) {
        this.catalogService = catalogService;
        this.profileService = profileService;
        this.bookingService = bookingService;
        this.notificationService = notificationService;
        this.institutionService = institutionService;
        this.providerManagementService = providerManagementService;
        this.staffService = staffService;
        this.availabilityService = availabilityService;
        this.adminQueryService = adminQueryService;
        this.seekerRegistrationService = seekerRegistrationService;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("homeProviders", catalogService.search("", null, null, "", "",
                null, null, null, "", "relevance").providers().stream().limit(6).toList());
        return "index";
    }

    @GetMapping("/privacy-policy")
    public String privacyPolicy() {
        return "privacy-policy";
    }

    @GetMapping("/terms-of-service")
    public String termsOfService() {
        return "terms-of-service";
    }

    @GetMapping("/services")
    public String services(Model model) {
        model.addAttribute("services", catalogService.listServices());
        return "services";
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
        try { if (category != null && !category.isBlank()) selectedCategory = ServiceCategory.valueOf(category); }
        catch (IllegalArgumentException ignored) { category = ""; }
        try { if (institution != null && !institution.isBlank()) institutionId = Long.valueOf(institution); }
        catch (NumberFormatException ignored) { institution = ""; }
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
        return "providers";
    }

    @GetMapping("/category/{category}/institutions")
    public String institutionsByCategory(@PathVariable String category, Model model) {
        try {
            ServiceCategory selected = ServiceCategory.valueOf(category.toUpperCase(java.util.Locale.ROOT));
            model.addAttribute("category", selected);
            var matches = catalogService.search("", selected, null, "", "",
                    null, null, null, "", "name");
            model.addAttribute("institutions", matches.institutions());
            model.addAttribute("directoryProviders", matches.providers());
            return "institutions";
        } catch (IllegalArgumentException ex) {
            return "redirect:/services";
        }
    }

    @GetMapping("/institutions/{institutionId}")
    public String institutionProfile(@PathVariable Long institutionId, Model model) {
        var institution = catalogService.findPublicInstitution(institutionId);
        if (institution == null) return "redirect:/providers";
        model.addAttribute("institution", institution);
        model.addAttribute("institutionProviders", catalogService.listVerifiedProvidersForInstitution(institutionId));
        return "institution-profile";
    }

    @GetMapping("/provider/{providerId}")
    public String providerProfile(@PathVariable Long providerId, Model model) {
        var provider = catalogService.findVerifiedProvider(providerId);
        if (provider == null) return "redirect:/providers";
        var providerDirectoryEntry = catalogService.search("", null, null, "", "",
                null, null, null, "", "relevance").providers().stream()
                .filter(item -> providerId.equals(item.id())).findFirst().orElse(null);
        if (providerDirectoryEntry == null) return "redirect:/providers";
        model.addAttribute("provider", provider);
        model.addAttribute("providerDirectoryEntry", providerDirectoryEntry);
        model.addAttribute("providerHasAvailability", providerDirectoryEntry.available());
        return "provider-profile";
    }

    @GetMapping("/appointment/request/{providerId}")
    public String appointmentRequestPrompt(@PathVariable Long providerId, Authentication authentication,
                                           HttpSession session, Model model) {
        var provider = catalogService.findVerifiedProvider(providerId);
        if (provider == null) return "redirect:/providers";
        if (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getPrincipal())) {
            return "redirect:/book/" + providerId;
        }
        session.setAttribute("conversationHubAppointmentTarget", "/book/" + providerId);
        model.addAttribute("provider", provider);
        return "appointment-sign-in";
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
        if ("time".equals(clear)) { timeFrom = null; timeTo = null; }
        if ("institution".equals(clear)) institution = null;
        if ("specialization".equals(clear)) specialization = null;
        if ("sort".equals(clear)) sort = "relevance";
        ServiceCategory selectedCategory = null;
        Long selectedInstitution = null;
        java.time.LocalDate selectedDate = null;
        java.time.LocalTime selectedTimeFrom = null;
        java.time.LocalTime selectedTimeTo = null;
        String warning = null;
        try { if (category != null && !category.isBlank()) selectedCategory = ServiceCategory.valueOf(category); }
        catch (IllegalArgumentException ex) { warning = "search.warning.category"; }
        try { if (institution != null && !institution.isBlank()) selectedInstitution = Long.valueOf(institution); }
        catch (NumberFormatException ex) { warning = "search.warning.institution"; }
        try { if (date != null && !date.isBlank()) selectedDate = java.time.LocalDate.parse(date); }
        catch (java.time.format.DateTimeParseException ex) { warning = "search.warning.date"; }
        try { if (timeFrom != null && !timeFrom.isBlank()) selectedTimeFrom = java.time.LocalTime.parse(timeFrom); }
        catch (java.time.format.DateTimeParseException ex) { warning = "search.warning.timeFrom"; }
        try { if (timeTo != null && !timeTo.isBlank()) selectedTimeTo = java.time.LocalTime.parse(timeTo); }
        catch (java.time.format.DateTimeParseException ex) { warning = "search.warning.timeTo"; }
        if (selectedTimeFrom != null && selectedTimeTo != null && !selectedTimeTo.isAfter(selectedTimeFrom)) {
            warning = "search.warning.timeRange";
            selectedTimeTo = null;
        }
        String selectedAvailability = "available".equals(availability) || "unavailable".equals(availability)
                ? availability : "";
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
        return "search";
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
        model.addAttribute("me", me);
        model.addAttribute("notifications", notificationService.listMine(authentication.getName()));
        model.addAttribute("unreadCount", notificationService.unreadCount(authentication.getName()));

        switch (me.accountType()) {
            case SEEKER -> model.addAttribute("bookings", bookingService.myBookings(authentication.getName()));
            case INDEPENDENT_PROVIDER, INSTITUTIONAL_PROVIDER ->
                    model.addAttribute("bookings", bookingService.providerBookings(authentication.getName()));
            case CENTER_MANAGER, APPOINTMENT_OFFICER ->
                    model.addAttribute("bookings", bookingService.institutionBookings(authentication.getName()));
            case MAIN_ADMIN -> {
                model.addAttribute("pendingInstitutions", institutionService.listPending());
                model.addAttribute("pendingProviders", providerManagementService.listPendingIndependentProviders(authentication.getName()));
                model.addAttribute("bookings", adminQueryService.allBookings());
                model.addAttribute("auditLogs", adminQueryService.recentAuditLogs());
            }
        }
        return "dashboard/index";
    }

    @GetMapping("/book/{providerId}")
    public String book(@PathVariable Long providerId, Model model) {
        model.addAttribute("providerId", providerId);
        model.addAttribute("slots", catalogService.listAvailableSlots(providerId));
        model.addAttribute("booking", new CreateBookingRequest(providerId, null, "", false, "", ""));
        return "booking";
    }

    @PostMapping("/book")
    public String submitBooking(Authentication authentication,
                                @Valid @ModelAttribute("booking") CreateBookingRequest request,
                                BindingResult bindingResult,
                                RedirectAttributes redirectAttributes) {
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
        try { bookingService.approve(id, auth.getName(), null); ra.addFlashAttribute("success", "Booking approved."); }
        catch (Exception e) { ra.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/reject")
    public String rejectBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try { bookingService.reject(id, auth.getName(), null); ra.addFlashAttribute("success", "Booking rejected."); }
        catch (Exception e) { ra.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/cancel")
    public String cancelBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try { bookingService.cancelBySeeker(id, auth.getName(), null); ra.addFlashAttribute("success", "Booking cancelled."); }
        catch (Exception e) { ra.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/bookings/{id}/complete")
    public String completeBooking(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try { bookingService.complete(id, auth.getName()); ra.addFlashAttribute("success", "Booking completed."); }
        catch (Exception e) { ra.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/dashboard";
    }

    @PostMapping("/dashboard/admin/institutions/{id}/approve")
    public String approveInstitution(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
        try { institutionService.approve(id, auth.getName()); ra.addFlashAttribute("success", "Institution approved."); }
        catch (Exception e) { ra.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/dashboard";
    }
}
