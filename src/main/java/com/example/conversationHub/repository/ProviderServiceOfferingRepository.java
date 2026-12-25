package com.example.conversationHub.repository;

import com.example.conversationHub.domain.ProviderServiceOffering;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProviderServiceOfferingRepository extends JpaRepository<ProviderServiceOffering, Long> {
    List<ProviderServiceOffering> findByProviderIdOrderByNameAsc(Long providerId);

    List<ProviderServiceOffering> findByProviderIdAndActiveTrueOrderByNameAsc(Long providerId);

    Optional<ProviderServiceOffering> findByIdAndProviderId(Long id, Long providerId);

    long countByProviderIdAndActiveTrue(Long providerId);
}
