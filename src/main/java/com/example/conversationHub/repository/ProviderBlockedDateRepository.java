package com.example.conversationHub.repository;

import com.example.conversationHub.domain.ProviderBlockedDate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ProviderBlockedDateRepository extends JpaRepository<ProviderBlockedDate, Long> {
    List<ProviderBlockedDate> findByProviderIdOrderByBlockedDateAsc(Long providerId);

    boolean existsByProviderIdAndBlockedDate(Long providerId, LocalDate blockedDate);

    Optional<ProviderBlockedDate> findByIdAndProviderId(Long id, Long providerId);
}
