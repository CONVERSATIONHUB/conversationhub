package com.example.conversationHub.config;

import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration
public class AdminBootstrap {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    @Bean
    @Order(1)
    CommandLineRunner bootstrapAdmin(AppUserRepository userRepository,
                                     AccountService accountService,
                                     @Value("${app.admin.bootstrap.enabled:false}") boolean enabled,
                                     @Value("${app.admin.name:}") String name,
                                     @Value("${app.admin.phone:}") String phone,
                                     @Value("${app.admin.email:}") String email,
                                     @Value("${app.admin.password:}") String password) {
        return args -> {
            if (!enabled) {
                return;
            }
            if (name.isBlank() || phone.isBlank() || email.isBlank()
                    || password.length() < 16 || password.length() > 100) {
                throw new IllegalStateException(
                        "Admin bootstrap requires configured name, phone, email, and a 16-100 character password");
            }
            if (userRepository.findByPhone(phone).isPresent()
                    || userRepository.findByEmail(email).isPresent()) {
                return;
            }
            accountService.createUser(
                    name,
                    phone,
                    email,
                    password,
                    AccountType.MAIN_ADMIN,
                    "MAIN_ADMIN",
                    LanguageCode.EN,
                    null,
                    true
            );
            log.info("Bootstrapped configured main administrator account");
        };
    }
}
