package com.example.conversationHub.service;

import com.example.conversationHub.domain.AuditLog;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.repository.AuditLogRepository;
import com.example.conversationHub.web.dto.InstitutionAuditView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class InstitutionAuditService {

    private final AuditLogRepository auditLogRepository;
    private final InstitutionAccessService accessService;

    public InstitutionAuditService(AuditLogRepository auditLogRepository,
                                   InstitutionAccessService accessService) {
        this.auditLogRepository = auditLogRepository;
        this.accessService = accessService;
    }

    public List<InstitutionAuditView> list(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.AUDIT_VIEW);
        return auditLogRepository.findTop100ByInstitution_IdOrderByPerformedAtDesc(institutionId)
                .stream()
                .map(this::toView)
                .toList();
    }

    private InstitutionAuditView toView(AuditLog log) {
        return new InstitutionAuditView(log.getId(), log.getAction(), log.getEntityType(),
                log.getEntityId(), log.getUser() == null ? null : log.getUser().getName(),
                log.getPerformedAt());
    }
}
