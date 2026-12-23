package com.example.conversationHub.config;

import com.example.conversationHub.service.InstitutionRbacMigrationService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Applies the institution RBAC migration after the platform role and admin bootstrap runners.
 */
@Configuration
public class InstitutionRbacBootstrap {

    @Bean
    @Order(2)
    CommandLineRunner migrateInstitutionRbac(
            InstitutionRbacMigrationService migrationService) {
        return args -> migrationService.migrateExistingInstitutions();
    }
}
