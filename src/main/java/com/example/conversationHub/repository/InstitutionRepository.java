package com.example.conversationHub.repository;

import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InstitutionRepository extends JpaRepository<Institution, Long> {
    List<Institution> findByStatus(InstitutionStatus status);
    List<Institution> findByStatusIn(List<InstitutionStatus> statuses);
    long countByStatus(InstitutionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Institution i where i.id = :id")
    Optional<Institution> findByIdForUpdate(@Param("id") Long id);
}
