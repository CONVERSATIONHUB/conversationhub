package com.example.conversationHub.repository;

import com.example.conversationHub.domain.InstitutionMembership;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InstitutionMembershipRepository extends JpaRepository<InstitutionMembership, Long> {

    @EntityGraph(attributePaths = {"role", "role.permissions", "user", "institution"})
    Optional<InstitutionMembership> findByInstitution_IdAndUser_Id(Long institutionId, Long userId);

    @EntityGraph(attributePaths = {"role", "role.permissions", "user"})
    List<InstitutionMembership> findByInstitution_IdOrderByUser_NameAsc(Long institutionId);

    @EntityGraph(attributePaths = {"role", "role.permissions", "institution"})
    List<InstitutionMembership> findByUser_IdAndActiveTrue(Long userId);

    boolean existsByInstitution_IdAndUser_Id(Long institutionId, Long userId);

    long countByRole_Id(Long roleId);

    List<InstitutionMembership> findByInstitution_IdAndActiveTrue(Long institutionId);
}
