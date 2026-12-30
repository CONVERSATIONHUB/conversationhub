package com.example.conversationHub.repository;

import com.example.conversationHub.domain.SlotRecurrence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.LocalDate;
import java.time.LocalTime;

public interface SlotRecurrenceRepository extends JpaRepository<SlotRecurrence, Long> {

    List<SlotRecurrence> findByProviderIdOrderByDayOfWeekAscStartTimeAsc(Long providerId);

    List<SlotRecurrence> findByProviderIdAndActiveTrueOrderByDayOfWeekAscStartTimeAsc(Long providerId);

    @Query("select distinct r.provider.id from SlotRecurrence r "
            + "where r.active = true and r.validUntil >= :date")
    List<Long> findProviderIdsWithActiveSchedules(@Param("date") LocalDate date);

    boolean existsByProviderIdAndDayOfWeekAndStartTimeLessThanAndEndTimeGreaterThanAndValidFromLessThanEqualAndValidUntilGreaterThanEqual(
            Long providerId, Integer dayOfWeek, LocalTime endTime, LocalTime startTime,
            LocalDate validUntil, LocalDate validFrom);

    boolean existsByProviderIdAndActiveTrueAndDayOfWeekAndStartTimeLessThanAndEndTimeGreaterThanAndValidFromLessThanEqualAndValidUntilGreaterThanEqual(
            Long providerId, Integer dayOfWeek, LocalTime endTime, LocalTime startTime,
            LocalDate validUntil, LocalDate validFrom);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SlotRecurrence r where r.provider.id = :providerId")
    List<SlotRecurrence> findByProviderIdForUpdate(@Param("providerId") Long providerId);
}
