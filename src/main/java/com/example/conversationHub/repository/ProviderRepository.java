package com.example.conversationHub.repository;

import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ProviderRegistrationSource;
import com.example.conversationHub.domain.enums.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface ProviderRepository extends JpaRepository<Provider, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Provider p where p.id = :id")
    Optional<Provider> findByIdForUpdate(@Param("id") Long id);
    Optional<Provider> findByUserId(Long userId);

    List<Provider> findByVerificationStatus(VerificationStatus status);

    List<Provider> findByInstitution_Id(Long institutionId);

    List<Provider> findByInstitution_IdAndVerificationStatus(
            Long institutionId, VerificationStatus status);

    List<Provider> findByInstitutionIsNull();

    List<Provider> findByInstitutionIsNullAndVerificationStatus(VerificationStatus status);

    List<Provider> findByInstitutionIsNullAndRegistrationSource(ProviderRegistrationSource source);

    long countByInstitutionIsNullAndLifecycleStatus(ProviderLifecycleStatus status);

    long countByInstitutionIsNullAndRegistrationSource(ProviderRegistrationSource source);

    long countByRegisteredBy_Id(Long userId);

    long countByInstitutionIsNull();

    long countByInstitutionIsNullAndRegisteredBy_Id(Long userId);

    long countByInstitutionIsNullAndVerificationStatus(VerificationStatus status);

    long countByLifecycleStatus(ProviderLifecycleStatus status);

    long countByVerificationStatus(VerificationStatus status);

    @Query("""
            select s.category as category, count(p) as count
            from Provider p left join p.service s
            group by s.category
            """)
    List<CategoryCount> countByServiceCategory();

    @Query("""
            select s.category as category, count(p) as count
            from Provider p left join p.service s
            where p.institution is null
            group by s.category
            """)
    List<CategoryCount> countIndependentByServiceCategory();

    List<Provider> findByPublishedTrueAndActiveTrueAndVerificationStatus(VerificationStatus status);

    List<Provider> findByPublishedTrueAndActiveTrueAndLifecycleStatus(ProviderLifecycleStatus status);

    List<Provider> findByService_Category(ServiceCategory category);

    interface CategoryCount {
        ServiceCategory getCategory();
        long getCount();
    }
}
