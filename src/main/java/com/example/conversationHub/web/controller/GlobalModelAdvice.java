package com.example.conversationHub.web.controller;

import com.example.conversationHub.service.WebRoleVisibilityService;
import com.example.conversationHub.web.dto.RoleVisibilityView;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.util.UriComponentsBuilder;

@ControllerAdvice
public class GlobalModelAdvice {

    private final WebRoleVisibilityService roleVisibilityService;

    public GlobalModelAdvice(WebRoleVisibilityService roleVisibilityService) {
        this.roleVisibilityService = roleVisibilityService;
    }

    @ModelAttribute("ui")
    public RoleVisibilityView ui(Authentication authentication, HttpServletRequest request) {
        if (authentication == null || request.getRequestURI().startsWith("/api/")) {
            return RoleVisibilityView.none();
        }
        return roleVisibilityService.forUsername(authentication.getName());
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
