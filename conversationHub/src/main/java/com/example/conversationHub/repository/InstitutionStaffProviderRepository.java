package com.example.conversationHub.repository;

import com.example.conversationHub.domain.InstitutionStaffProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface InstitutionStaffProviderRepository extends JpaRepository<InstitutionStaffProvider, Long> {

    List<InstitutionStaffProvider> findByMembership_Id(Long membershipId);

    List<InstitutionStaffProvider> findByMembership_IdIn(Collection<Long> membershipIds);

    boolean existsByMembership_IdAndProvider_Id(Long membershipId, Long providerId);

    void deleteByMembership_Id(Long membershipId);
}
