package com.example.conversationHub.security;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.repository.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class MustChangePasswordFilter extends OncePerRequestFilter {

    private static final String CHANGE_PASSWORD_PATH = "/account/change-password";
    private final AppUserRepository userRepository;

    public MustChangePasswordFilter(AppUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || isAllowedDuringPasswordChange(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        AppUser user = userRepository.findByPhone(authentication.getName())
                .or(() -> userRepository.findByEmail(authentication.getName()))
                .orElse(null);
        if (user == null || !user.isMustChangePassword()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.startsWith("/api/")) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN,
                    "Change the temporary password before continuing");
        } else {
            // Keep the redirect inside the deployed application when it uses a servlet
            // context path (for example, /conversationHub). A root-relative redirect
            // otherwise sends first-login users to a URL with no Spring MVC mapping.
            response.sendRedirect(response.encodeRedirectURL(
                    request.getContextPath() + CHANGE_PASSWORD_PATH));
        }
    }

    private boolean isAllowedDuringPasswordChange(String path) {
        return CHANGE_PASSWORD_PATH.equals(path)
                || "/logout".equals(path)
                || path.startsWith("/css/")
                || path.startsWith("/js/")
                || path.startsWith("/images/")
                || "/favicon.ico".equals(path);
    }
}
