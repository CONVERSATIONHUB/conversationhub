package com.example.conversationHub.repository;

import com.example.conversationHub.domain.InstitutionServiceCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InstitutionServiceCategoryRepository extends JpaRepository<InstitutionServiceCategory, Long> {
    List<InstitutionServiceCategory> findByInstitution_Id(Long institutionId);

    List<InstitutionServiceCategory> findByInstitution_IdIn(List<Long> institutionIds);

    void deleteByInstitution_Id(Long institutionId);
}
