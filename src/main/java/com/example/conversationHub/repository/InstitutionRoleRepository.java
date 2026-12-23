package com.example.conversationHub.repository;

import com.example.conversationHub.domain.InstitutionRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InstitutionRoleRepository extends JpaRepository<InstitutionRole, Long> {

    @EntityGraph(attributePaths = "permissions")
    List<InstitutionRole> findByInstitution_IdOrderByNameAsc(Long institutionId);

    @EntityGraph(attributePaths = "permissions")
    Optional<InstitutionRole> findByIdAndInstitution_Id(Long id, Long institutionId);

    @EntityGraph(attributePaths = "permissions")
    Optional<InstitutionRole> findByInstitution_IdAndSystemKey(Long institutionId, String systemKey);

    boolean existsByInstitution_IdAndNameIgnoreCase(Long institutionId, String name);

    boolean existsByInstitution_IdAndNameIgnoreCaseAndIdNot(Long institutionId, String name, Long id);
}
