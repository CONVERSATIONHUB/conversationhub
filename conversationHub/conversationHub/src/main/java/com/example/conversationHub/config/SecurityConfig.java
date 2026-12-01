package com.example.conversationHub.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        SavedRequestAwareAuthenticationSuccessHandler savedRequestHandler =
                new SavedRequestAwareAuthenticationSuccessHandler();
        savedRequestHandler.setDefaultTargetUrl("/dashboard");
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/services", "/category/*/institutions", "/institutions/*", "/provider/*", "/appointment/request/*",
                                "/providers", "/search", "/privacy-policy", "/terms-of-service",
                                "/register", "/register/**",
                                "/login", "/error", "/css/**", "/js/**", "/images/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register/**").permitAll()
                        .requestMatchers("/api/public/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("MAIN_ADMIN")
                        .requestMatchers("/api/institutions/**")
                        .hasAnyRole("CENTER_MANAGER", "MAIN_ADMIN")
                        .anyRequest().authenticated()
                )
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler((request, response, authentication) -> {
                            Object target = request.getSession(false) == null ? null
                                    : request.getSession(false).getAttribute("conversationHubAppointmentTarget");
                            if (target instanceof String path && path.matches("/book/[0-9]+")) {
                                request.getSession(false).removeAttribute("conversationHubAppointmentTarget");
                                response.sendRedirect(path);
                            } else {
                                savedRequestHandler.onAuthenticationSuccess(request, response, authentication);
                            }
                        })
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/").permitAll())
                .httpBasic(Customizer.withDefaults());

        return http.build();
    }
}
