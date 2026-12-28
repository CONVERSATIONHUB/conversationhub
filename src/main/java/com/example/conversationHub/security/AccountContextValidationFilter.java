package com.example.conversationHub.security;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.repository.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stops an authenticated session from continuing with authorities loaded before an account
 * type or active-state change. The database account is authoritative for rendered dashboards.
 */
public class AccountContextValidationFilter extends OncePerRequestFilter {

    private final AppUserRepository userRepository;

    public AccountContextValidationFilter(AppUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setHeader("Cache-Control", "no-store, max-age=0");
        response.setHeader("Pragma", "no-cache");

        AppUser user = userRepository.findByPhone(authentication.getName())
                .or(() -> userRepository.findByEmail(authentication.getName()))
                .orElse(null);
        String expected = user == null || user.getAccountType() == null
                ? null : "ROLE_" + user.getAccountType().name();
        Set<String> actual = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        Set<String> actualRoles = actual.stream()
                .filter(authority -> authority.startsWith("ROLE_"))
                .collect(Collectors.toSet());

        if (user == null || !user.isActive() || expected == null
                || user.getAccountType() == AccountType.INSTITUTIONAL_PROVIDER
                || actualRoles.size() != 1 || !actualRoles.contains(expected)) {
            SecurityContextHolder.clearContext();
            var session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader("Cache-Control", "no-store");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
