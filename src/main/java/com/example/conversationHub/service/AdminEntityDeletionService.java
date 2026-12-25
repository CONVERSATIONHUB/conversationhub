package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.AdminDeletionType;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.web.dto.AdminEntityDeletionRequest;
import com.example.conversationHub.web.dto.ProviderDeletionTargetView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional
public class AdminEntityDeletionService {

    private final AppUserRepository userRepository;
    private final InstitutionRepository institutionRepository;
    private final ProviderRepository providerRepository;
    private final JdbcTemplate jdbcTemplate;
    private final CurrentUserService currentUserService;
    private final UserAdminService userAdminService;
    private final InstitutionService institutionService;
    private final ProviderManagementService providerManagementService;
    private final AuditService auditService;

    public AdminEntityDeletionService(AppUserRepository userRepository,
                                      InstitutionRepository institutionRepository,
                                      ProviderRepository providerRepository,
                                      JdbcTemplate jdbcTemplate,
                                      CurrentUserService currentUserService,
                                      UserAdminService userAdminService,
                                      InstitutionService institutionService,
                                      ProviderManagementService providerManagementService,
                                      AuditService auditService) {
        this.userRepository = userRepository;
        this.institutionRepository = institutionRepository;
        this.providerRepository = providerRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.currentUserService = currentUserService;
        this.userAdminService = userAdminService;
        this.institutionService = institutionService;
        this.providerManagementService = providerManagementService;
        this.auditService = auditService;
    }

    public String deleteUser(Long id, AdminEntityDeletionRequest request, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        AppUser target = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (actor.getId().equals(id)) {
            throw new ForbiddenException("The Main Admin account cannot delete itself");
        }
        String reason = validate(request);
        if (request.deletionType() == AdminDeletionType.PARTIAL) {
            userAdminService.setActive(id, false, actorUsername);
            recordDeletion(actor, "APP_USER_PARTIALLY_DELETED", "APP_USER", id, reason);
            return "Account deactivated; linked records were retained.";
        }
        requireNoLinkedRecords("app_user", id);
        userRepository.delete(target);
        userRepository.flush();
        recordDeletion(actor, "APP_USER_PERMANENTLY_DELETED", "APP_USER", id, reason);
        return "Account permanently deleted.";
    }

    public String deleteInstitution(Long id, AdminEntityDeletionRequest request, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        institutionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        String reason = validate(request);
        if (request.deletionType() == AdminDeletionType.PARTIAL) {
            institutionService.suspendForAdminDeletion(id, actorUsername, reason);
            return "Institution suspended; linked records were retained.";
        }
        requireNoLinkedRecords("institution", id);
        institutionRepository.deleteById(id);
        institutionRepository.flush();
        recordDeletion(actor, "INSTITUTION_PERMANENTLY_DELETED", "INSTITUTION", id, reason);
        return "Institution permanently deleted.";
    }

    public String deleteProvider(Long id, AdminEntityDeletionRequest request, String actorUsername) {
        AppUser actor = requireAdmin(actorUsername);
        providerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        String reason = validate(request);
        if (request.deletionType() == AdminDeletionType.PARTIAL) {
            providerManagementService.changeAdminProviderLifecycle(id,
                    ProviderLifecycleStatus.INACTIVE, reason, actorUsername);
            recordDeletion(actor, "PROVIDER_PARTIALLY_DELETED", "PROVIDER", id, reason);
            return "Provider deactivated; linked records were retained.";
        }
        requireNoLinkedRecords("provider", id);
        providerRepository.deleteById(id);
        providerRepository.flush();
        recordDeletion(actor, "PROVIDER_PERMANENTLY_DELETED", "PROVIDER", id, reason);
        return "Provider permanently deleted.";
    }

    @Transactional(readOnly = true)
    public List<ProviderDeletionTargetView> providerTargets(String actorUsername) {
        requireAdmin(actorUsername);
        return providerRepository.findAll().stream()
                .map(provider -> new ProviderDeletionTargetView(provider.getId(),
                        provider.getInstitution() != null, provider.getLifecycleStatus()))
                .toList();
    }

    private void requireNoLinkedRecords(String tableName, Long id) {
        List<ForeignKeyReference> references = exportedReferences(tableName);
        for (ForeignKeyReference reference : references) {
            String table = quoteIdentifier(reference.table());
            String column = quoteIdentifier(reference.column());
            Boolean linked = jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE " + column + " = ?)",
                    Boolean.class, id);
            if (Boolean.TRUE.equals(linked)) {
                throw new IllegalStateException(
                        "Permanent deletion is unavailable because linked records exist. Choose Partial.");
            }
        }
    }

    private List<ForeignKeyReference> exportedReferences(String tableName) {
        return jdbcTemplate.execute((ConnectionCallback<List<ForeignKeyReference>>) connection -> {
            DatabaseMetaData metadata = connection.getMetaData();
            List<ForeignKeyReference> result = new ArrayList<>();
            String schema;
            try {
                schema = connection.getSchema();
            } catch (java.sql.SQLFeatureNotSupportedException ignored) {
                schema = null;
            }
            for (String tableVariant : List.of(tableName, tableName.toUpperCase(java.util.Locale.ROOT))) {
                try (var keys = metadata.getExportedKeys(connection.getCatalog(), schema, tableVariant)) {
                    while (keys.next()) {
                        ForeignKeyReference reference = new ForeignKeyReference(
                                keys.getString("FKTABLE_NAME"), keys.getString("FKCOLUMN_NAME"));
                        if (!result.contains(reference)) {
                            result.add(reference);
                        }
                    }
                }
            }
            if (result.isEmpty()) {
                for (String tableVariant : List.of(tableName, tableName.toUpperCase(java.util.Locale.ROOT))) {
                    try (var keys = metadata.getExportedKeys(connection.getCatalog(), null, tableVariant)) {
                        while (keys.next()) {
                            ForeignKeyReference reference = new ForeignKeyReference(
                                    keys.getString("FKTABLE_NAME"), keys.getString("FKCOLUMN_NAME"));
                            if (!result.contains(reference)) {
                                result.add(reference);
                            }
                        }
                    }
                }
            }
            return result;
        });
    }

    private String quoteIdentifier(String value) {
        if (!StringUtils.hasText(value) || !value.matches("[A-Za-z0-9_]+")) {
            throw new IllegalStateException("Unexpected database identifier in foreign key metadata");
        }
        return "`" + value + "`";
    }

    private String validate(AdminEntityDeletionRequest request) {
        if (request == null || request.deletionType() == null) {
            throw new IllegalArgumentException("Deletion type is required");
        }
        if (request.reason() != null && request.reason().trim().length() > 1000) {
            throw new IllegalArgumentException("Reason must not exceed 1000 characters");
        }
        return StringUtils.hasText(request.reason()) ? request.reason().trim() : null;
    }

    private void recordDeletion(AppUser actor, String action, String entityType, Long id, String reason) {
        if (reason == null) {
            auditService.record(actor, action, entityType, id);
        } else {
            auditService.recordReason(actor, action, entityType, id, reason);
        }
    }

    private AppUser requireAdmin(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return actor;
    }

    private record ForeignKeyReference(String table, String column) {
    }
}
