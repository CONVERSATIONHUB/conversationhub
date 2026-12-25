package com.example.conversationHub.repository;

import com.example.conversationHub.domain.InstitutionMembership;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InstitutionMembershipRepository extends JpaRepository<InstitutionMembership, Long> {

    @EntityGraph(attributePaths = {"role", "role.permissions", "user", "institution"})
    Optional<InstitutionMembership> findByInstitution_IdAndUser_Id(Long institutionId, Long userId);

    @EntityGraph(attributePaths = {"role", "role.permissions", "user"})
    List<InstitutionMembership> findByInstitution_IdOrderByUser_NameAsc(Long institutionId);

    @EntityGraph(attributePaths = {"role", "role.permissions", "institution"})
    List<InstitutionMembership> findByUser_IdAndActiveTrue(Long userId);

    @EntityGraph(attributePaths = {"role", "role.permissions", "institution"})
    List<InstitutionMembership> findByUser_Id(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"role", "role.permissions", "user", "institution"})
    @Query("select m from InstitutionMembership m where m.institution.id = :institutionId "
            + "and m.user.id = :userId")
    Optional<InstitutionMembership> findByInstitution_IdAndUser_IdForUpdate(
            @Param("institutionId") Long institutionId, @Param("userId") Long userId);

    boolean existsByInstitution_IdAndUser_Id(Long institutionId, Long userId);

    boolean existsByUser_IdAndActiveTrue(Long userId);

    long countByRole_Id(Long roleId);

    List<InstitutionMembership> findByInstitution_IdAndActiveTrue(Long institutionId);
}
