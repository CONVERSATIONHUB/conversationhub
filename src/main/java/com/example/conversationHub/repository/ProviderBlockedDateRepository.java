package com.example.conversationHub.repository;

import com.example.conversationHub.domain.ProviderBlockedDate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface ProviderBlockedDateRepository extends JpaRepository<ProviderBlockedDate, Long> {
    List<ProviderBlockedDate> findByProviderIdOrderByBlockedDateAsc(Long providerId);

    boolean existsByProviderIdAndBlockedDate(Long providerId, LocalDate blockedDate);

    boolean existsByProviderIdAndBlockedDateAndStartTimeAndEndTime(
            Long providerId, LocalDate blockedDate, LocalTime startTime, LocalTime endTime);

    boolean existsByProviderIdAndBlockedDateAndStartTimeLessThanAndEndTimeGreaterThan(
            Long providerId, LocalDate blockedDate, LocalTime endTime, LocalTime startTime);

    List<ProviderBlockedDate> findByProviderIdAndBlockedDateBetweenOrderByBlockedDateAscStartTimeAsc(
            Long providerId, LocalDate from, LocalDate to);

    Optional<ProviderBlockedDate> findByIdAndProviderId(Long id, Long providerId);
}
