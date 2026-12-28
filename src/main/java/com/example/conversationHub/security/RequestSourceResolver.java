package com.example.conversationHub.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Uses forwarded client addresses only when the immediate peer is a configured trusted proxy. */
@Component
public class RequestSourceResolver {
    private final Set<String> trustedProxies;

    public RequestSourceResolver(@Value("${app.security.trusted-proxies:}") String configured) {
        trustedProxies = Arrays.stream(configured.split(","))
                .map(String::trim).filter(value -> !value.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    public String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank() || !trustedProxies.contains(remote)) return remote;
        List<String> chain = Arrays.stream(forwarded.split(","))
                .map(String::trim).filter(value -> !value.isEmpty()).toList();
        String current = remote;
        for (int i = chain.size() - 1; i >= 0 && trustedProxies.contains(current); i--) current = chain.get(i);
        return current;
    }

    public String currentSource() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return resolve(attributes.getRequest());
        }
        return "unknown-source";
    }
}
