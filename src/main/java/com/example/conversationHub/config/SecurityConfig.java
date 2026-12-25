package com.example.conversationHub.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.security.AccountContextValidationFilter;
import com.example.conversationHub.security.MustChangePasswordFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final LocaleAwareAuthenticationSuccessHandler authenticationSuccessHandler;
    private final AppUserRepository userRepository;

    public SecurityConfig(LocaleAwareAuthenticationSuccessHandler authenticationSuccessHandler,
                          AppUserRepository userRepository) {
        this.authenticationSuccessHandler = authenticationSuccessHandler;
        this.userRepository = userRepository;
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
                        .hasAnyRole("INDEPENDENT_PROVIDER", "INSTITUTIONAL_PROVIDER")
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
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/").permitAll())
                .httpBasic(Customizer.withDefaults())
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                                (RequestMatcher) request -> request.getServletPath().startsWith("/api/")));

        http.addFilterBefore(new AccountContextValidationFilter(userRepository), AuthorizationFilter.class);
        http.addFilterBefore(new MustChangePasswordFilter(userRepository), AuthorizationFilter.class);
        return http.build();
    }
}
