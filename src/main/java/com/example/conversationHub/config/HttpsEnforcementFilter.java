package com.example.conversationHub.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enforces HTTPS without Spring Security's legacy {@code requiresChannel} API, which is no
 * longer available in Spring Security 7. Forwarded protocol is accepted only from configured
 * proxy addresses.
 */
public class HttpsEnforcementFilter extends OncePerRequestFilter {

    private final boolean requireHttps;
    private final Set<String> trustedProxies;

    public HttpsEnforcementFilter(boolean requireHttps, String trustedProxies) {
        this.requireHttps = requireHttps;
        this.trustedProxies = Arrays.stream(trustedProxies.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (requireHttps && !isSecure(request)) {
            response.sendRedirect(httpsUrl(request));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isSecure(HttpServletRequest request) {
        if (request.isSecure()) {
            return true;
        }
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        return trustedProxies.contains(request.getRemoteAddr())
                && "https".equalsIgnoreCase(forwardedProto);
    }

    private String httpsUrl(HttpServletRequest request) {
        StringBuffer url = request.getRequestURL();
        String value = url.toString();
        if (value.startsWith("http://")) {
            value = "https://" + value.substring("http://".length());
        }
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            value = value + "?" + query;
        }
        return value;
    }
}
