package com.example.conversationHub.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.security.AccountContextValidationFilter;
import com.example.conversationHub.security.MustChangePasswordFilter;
import com.example.conversationHub.security.RequestSourceResolver;
import com.example.conversationHub.service.AuthenticationRateLimiter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final LocaleAwareAuthenticationSuccessHandler authenticationSuccessHandler;
    private final AppUserRepository userRepository;
    private final AuthenticationRateLimiter rateLimiter;
    private final RequestSourceResolver sourceResolver;

    public SecurityConfig(LocaleAwareAuthenticationSuccessHandler authenticationSuccessHandler,
                          AppUserRepository userRepository,
                          AuthenticationRateLimiter rateLimiter,
                          RequestSourceResolver sourceResolver) {
        this.authenticationSuccessHandler = authenticationSuccessHandler;
        this.userRepository = userRepository;
        this.rateLimiter = rateLimiter;
        this.sourceResolver = sourceResolver;
    }

    @Bean
    public FilterRegistrationBean<HttpsEnforcementFilter> httpsEnforcementFilter(
            @Value("${app.security.require-https:false}") boolean requireHttps,
            @Value("${app.security.trusted-proxies:}") String trustedProxies) {
        FilterRegistrationBean<HttpsEnforcementFilter> registration =
                new FilterRegistrationBean<>(new HttpsEnforcementFilter(requireHttps, trustedProxies));
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessionRegistry)
            throws Exception {
        AuthenticationEntryPoint basicFailureEntryPoint = (request, response, exception) -> {
            String username = null;
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.regionMatches(true, 0, "Basic ", 0, 6)) {
                try {
                    String decoded = new String(java.util.Base64.getDecoder().decode(authorization.substring(6).trim()),
                            java.nio.charset.StandardCharsets.UTF_8);
                    int colon = decoded.indexOf(':');
                    if (colon >= 0) username = decoded.substring(0, colon);
                } catch (IllegalArgumentException ignored) { username = "invalid-basic-credential"; }
            }
            long retry = rateLimiter.loginRetryAfter(username, sourceResolver.currentSource());
            if (retry > 0) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader("Retry-After", Long.toString(retry));
            } else {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
            }
        };
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/services", "/providers", "/register", "/register/**",
                                "/login", "/verify", "/verify/**", "/error",
                                "/css/**", "/js/**", "/images/**").permitAll()
                        .requestMatchers("/privacy-policy", "/terms-of-service", "/search",
                                "/category/**", "/institutions/**", "/provider/**", "/appointment/request/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register/institution")
                        .hasRole("MAIN_ADMIN")
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register/**").permitAll()
                        .requestMatchers("/api/public/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("MAIN_ADMIN")
                        .requestMatchers("/dashboard/admin", "/dashboard/admin/**").hasRole("MAIN_ADMIN")
                        .requestMatchers("/api/providers/me/**")
                        .hasRole("INDEPENDENT_PROVIDER")
                        // Institution access is permission-based. The services enforce the role,
                        // membership and provider scope; URL rules only require authentication.
                        .requestMatchers("/api/institutions/**").authenticated()
                        .requestMatchers("/book", "/book/**").hasRole("SEEKER")
                        .requestMatchers("/dashboard/bookings/*/approve", "/dashboard/bookings/*/reject",
                                "/dashboard/bookings/*/complete")
                        .authenticated()
                        .requestMatchers("/dashboard/bookings/*/cancel").authenticated()
                        .requestMatchers("/dashboard").authenticated()
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> {
                    session.sessionFixation(sessionFixation -> sessionFixation.migrateSession());
                    session.maximumSessions(-1).sessionRegistry(sessionRegistry);
                })
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(authenticationSuccessHandler)
                        .failureHandler((request, response, exception) -> {
                            String username = request.getParameter("username");
                            long retry = rateLimiter.loginRetryAfter(username, sourceResolver.currentSource());
                            if (retry > 0) {
                                response.sendRedirect(request.getContextPath() + "/login?rateLimited=" + retry);
                                response.setHeader("Retry-After", Long.toString(retry));
                            } else {
                                response.sendRedirect(request.getContextPath() + "/login?error");
                            }
                        })
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/").permitAll())
                .httpBasic(basic -> basic.authenticationEntryPoint(basicFailureEntryPoint))
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                basicFailureEntryPoint,
                                (RequestMatcher) request -> request.getServletPath().startsWith("/api/")));

        http.addFilterBefore(new AccountContextValidationFilter(userRepository), AuthorizationFilter.class);
        http.addFilterBefore(new MustChangePasswordFilter(userRepository), AuthorizationFilter.class);
        return http.build();
    }
}
