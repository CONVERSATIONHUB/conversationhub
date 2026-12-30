package com.example.conversationHub.web.controller;

import com.example.conversationHub.service.WebRoleVisibilityService;
import com.example.conversationHub.web.dto.RoleVisibilityView;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.service.CurrentUserService;
import com.example.conversationHub.service.InstitutionAccessService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ControllerAdvice
public class GlobalModelAdvice {

    private final WebRoleVisibilityService roleVisibilityService;
    private final com.example.conversationHub.config.IdentityVerificationProperties verificationProperties;
    private final CurrentUserService currentUserService;
    private final InstitutionAccessService institutionAccessService;

    public GlobalModelAdvice(WebRoleVisibilityService roleVisibilityService,
                             com.example.conversationHub.config.IdentityVerificationProperties verificationProperties,
                             CurrentUserService currentUserService,
                             InstitutionAccessService institutionAccessService) {
        this.roleVisibilityService = roleVisibilityService;
        this.verificationProperties = verificationProperties;
        this.currentUserService = currentUserService;
        this.institutionAccessService = institutionAccessService;
    }

    @ModelAttribute("identityVerificationEnabled")
    public boolean identityVerificationEnabled() {
        return verificationProperties.isEnabled();
    }

    @ModelAttribute("ui")
    public RoleVisibilityView ui(Authentication authentication, HttpServletRequest request) {
        if (authentication == null || request.getRequestURI().startsWith("/api/")) {
            return RoleVisibilityView.none();
        }
        return roleVisibilityService.forUsername(authentication.getName());
    }

    @ModelAttribute("institutionSidebarItems")
    public List<Map<String, Object>> institutionSidebarItems(Authentication authentication,
                                                              HttpServletRequest request) {
        if (authentication == null || request.getRequestURI().startsWith("/api/")) return List.of();
        RoleVisibilityView visibility = roleVisibilityService.forUsername(authentication.getName());
        if (!visibility.institutionStaff()) return List.of();
        List<InstitutionMembership> memberships = institutionAccessService.usableMemberships(
                currentUserService.require(authentication.getName()));
        if (memberships.isEmpty()) return List.of();
        var effectivePermissions = institutionAccessService.permissions(memberships.get(0));

        Map<String, Map<String, Object>> pages = new LinkedHashMap<>();
        for (InstitutionPermission permission : InstitutionPermission.values()) {
            if (!effectivePermissions.contains(permission)) continue;
            switch (permission) {
                case INSTITUTION_PROFILE_MANAGE -> addPage(pages, "profile", "sidebar.nav.institutionProfile", "institutions");
                case STAFF_MANAGE -> addPage(pages, "staff", "sidebar.nav.staffList", "staff");
                case ROLE_MANAGE -> addPage(pages, "roles", "sidebar.nav.roles", "roles");
                case PROVIDER_MANAGE -> {
                    addPage(pages, "providers", "sidebar.nav.providerList", "providers");
                    addPage(pages, "services", "sidebar.nav.services", "services");
                }
                case PROVIDER_VERIFY -> addPage(pages, "providers", "sidebar.nav.providerList", "providers");
                case SCHEDULE_MANAGE_ALL, SCHEDULE_MANAGE_ASSIGNED ->
                        addScheduleGroup(pages, request.getRequestURI());
                case BOOKING_VIEW, BOOKING_DECIDE, BOOKING_CANCEL ->
                        addPage(pages, "appointments", "sidebar.nav.appointments", "appointments");
                case REPORT_VIEW, REPORT_EXPORT -> addPage(pages, "reports", "sidebar.nav.reports", "reports");
                case AUDIT_VIEW -> addPage(pages, "audit", "sidebar.nav.auditLogs", "audit");
            }
        }
        return new ArrayList<>(pages.values());
    }

    private static void addPage(Map<String, Map<String, Object>> pages, String page,
                                String label, String icon) {
        String route = "/dashboard/institution/" + page;
        pages.putIfAbsent(route, Map.of("label", label, "href", route, "route", route, "icon", icon, "show", true));
    }

    private static void addScheduleGroup(Map<String, Map<String, Object>> pages, String currentPath) {
        String base = "/dashboard/institution/";
        List<Map<String, Object>> items = List.of(
                Map.of("label", "institution.schedule.workingNav", "href", base + "working-schedule", "route", base + "working-schedule", "icon", "schedule", "show", true),
                Map.of("label", "institution.schedule.availabilityNav", "href", base + "availability", "route", base + "availability", "icon", "schedule", "show", true),
                Map.of("label", "institution.schedule.unavailableNav", "href", base + "unavailable", "route", base + "unavailable", "icon", "schedule", "show", true));
        pages.putIfAbsent("institution-schedule", Map.of(
                "key", "institution-schedule", "label", "sidebar.nav.schedulesAvailability", "icon", "schedule",
                "expanded", currentPath.startsWith(base + "working-schedule")
                        || currentPath.startsWith(base + "availability") || currentPath.startsWith(base + "unavailable"),
                "items", items, "show", true));
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI();
    }

    @ModelAttribute("languageSwitchUrl")
    public String languageSwitchUrl(HttpServletRequest request) {
        String nextLanguage = "sw".equals(currentLang(request)) ? "en" : "sw";
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(request.getRequestURI());
        // POST form fields can contain personal details or one-time tokens; never copy them
        // into rendered navigation links. GET filters remain available when switching language.
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            request.getParameterMap().forEach((name, values) -> {
                if (!"lang".equals(name)) {
                    builder.queryParam(name, (Object[]) values);
                }
            });
        }
        builder.queryParam("lang", nextLanguage);
        return builder.build().encode().toUriString();
    }

    @ModelAttribute("currentLang")
    public String currentLang(HttpServletRequest request) {
        Object locale = request.getAttribute(org.springframework.web.servlet.DispatcherServlet.LOCALE_RESOLVER_ATTRIBUTE);
        String lang = request.getParameter("lang");
        if (lang != null && !lang.isBlank()) {
            return lang.toLowerCase();
        }
        if (locale instanceof org.springframework.web.servlet.LocaleResolver resolver) {
            java.util.Locale resolved = resolver.resolveLocale(request);
            return resolved.getLanguage();
        }
        java.util.Locale current = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        return current == null ? "en" : current.getLanguage();
    }
}
