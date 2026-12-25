package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AuditLog;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.repository.AuditLogRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(AppUser actor, String action, String entityType, Long entityId) {
        record(actor, action, entityType, entityId, null);
    }

    @Transactional
    public void record(AppUser actor, String action, String entityType, Long entityId, String details) {
        AuditLog log = new AuditLog();
        log.setUser(actor);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details);
        auditLogRepository.save(log);
    }

    @Transactional
    public void recordInstitution(AppUser actor, Institution institution, String action,
                                  String entityType, Long entityId, Map<String, ?> details) {
        AuditLog log = new AuditLog();
        log.setUser(actor);
        log.setInstitution(institution);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(serializeDetails(details));
        auditLogRepository.save(log);
    }

    @Transactional
    public void recordReason(AppUser actor, String action, String entityType, Long entityId, String reason) {
        try {
            record(actor, action, entityType, entityId,
                    objectMapper.writeValueAsString(Map.of("reason", reason)));
        } catch (JacksonException e) {
            throw new IllegalStateException("Could not serialize audit details", e);
        }
    }

    private String serializeDetails(Map<String, ?> details) {
        if (details == null || details.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JacksonException e) {
            throw new IllegalStateException("Could not serialize audit details", e);
        }
    }
}
