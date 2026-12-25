package com.example.conversationHub.repository;

import com.example.conversationHub.domain.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByEntityTypeAndEntityId(String entityType, Long entityId);

    List<AuditLog> findTop200ByOrderByPerformedAtDesc();

    List<AuditLog> findTop100ByInstitution_IdOrderByPerformedAtDesc(Long institutionId);

    List<AuditLog> findTop200ByEntityTypeInOrderByPerformedAtDesc(List<String> entityTypes);

    List<AuditLog> findByEntityTypeAndEntityIdOrderByPerformedAtDesc(String entityType, Long entityId);
}
