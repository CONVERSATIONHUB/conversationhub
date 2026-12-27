package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AuditLog;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.repository.AuditLogRepository;
import com.example.conversationHub.web.dto.AuditLogView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class AdminQueryService {

    private final AuditLogRepository auditLogRepository;
    private final CurrentUserService currentUserService;

    public AdminQueryService(AuditLogRepository auditLogRepository,
                             CurrentUserService currentUserService) {
        this.auditLogRepository = auditLogRepository;
        this.currentUserService = currentUserService;
    }

    private List<AuditLogView> recentAuditLogs() {
        return auditLogRepository.findTop200ByEntityTypeInOrderByPerformedAtDesc(
                        List.of("INSTITUTION", "PROVIDER", "APP_USER"))
                .stream()
                .map(this::toAuditView)
                .toList();
    }

    /** Role-checked variant used by the REST controller. */
    public List<AuditLogView> recentAuditLogs(String username) {
        requireAdmin(username);
        return recentAuditLogs();
    }

    private void requireAdmin(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
    }

    private AuditLogView toAuditView(AuditLog log) {
        String entityType = log.getEntityType();
        Long entityId = log.getEntityId();
        // Sanitize identifiers that would let Main Admin browse private individual records.
        if ("PROVIDER".equals(entityType) || "APP_USER".equals(entityType)) {
            entityId = null;
        }
        return new AuditLogView(
                log.getId(),
                null,
                log.getAction(),
                entityType,
                entityId,
                log.getPerformedAt()
        );
    }
}
