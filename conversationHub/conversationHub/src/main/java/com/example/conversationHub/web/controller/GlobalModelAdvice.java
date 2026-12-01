package com.example.conversationHub.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.util.UriComponentsBuilder;

@ControllerAdvice
public class GlobalModelAdvice {

    @ModelAttribute("currentUri")
    public String currentUri(HttpServletRequest request) {
        return request.getRequestURI();
    }

    @ModelAttribute("languageSwitchUrl")
    public String languageSwitchUrl(HttpServletRequest request) {
        String nextLanguage = "sw".equals(currentLang(request)) ? "en" : "sw";
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(request.getRequestURI());
        request.getParameterMap().forEach((name, values) -> {
            if (!"lang".equals(name)) builder.queryParam(name, (Object[]) values);
        });
        builder.queryParam("lang", nextLanguage);
        return builder.build().encode().toUriString();
    }

    @ModelAttribute("currentLang")
    public String currentLang(HttpServletRequest request) {
        Object locale = request.getAttribute(org.springframework.web.servlet.DispatcherServlet.LOCALE_RESOLVER_ATTRIBUTE);
        if (locale instanceof org.springframework.web.servlet.LocaleResolver resolver) {
            return resolver.resolveLocale(request).getLanguage();
        }
        return request.getLocale().getLanguage();
    }
}
