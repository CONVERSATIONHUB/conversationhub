package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.SlotRecurrence;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.SlotRecurrenceRepository;
import com.example.conversationHub.web.dto.RecurrenceRequest;
import com.example.conversationHub.web.dto.RecurrenceView;
import com.example.conversationHub.web.dto.SlotResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional
public class SlotRecurrenceService {

    private final SlotRecurrenceRepository recurrenceRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final ProviderRepository providerRepository;
    private final AvailabilityService availabilityService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public SlotRecurrenceService(SlotRecurrenceRepository recurrenceRepository,
                                 AvailabilitySlotRepository slotRepository,
                                 ProviderRepository providerRepository,
                                 AvailabilityService availabilityService,
                                 CurrentUserService currentUserService,
                                 AuditService auditService) {
        this.recurrenceRepository = recurrenceRepository;
        this.slotRepository = slotRepository;
        this.providerRepository = providerRepository;
        this.availabilityService = availabilityService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    public Long createRecurrence(Long providerId, String username, RecurrenceRequest request) {
        AppUser actor = currentUserService.require(username);
        Provider provider = availabilityService.lockManagedProvider(actor, providerId);
        validate(request);
        LocalDate validUntil = request.validUntil() == null
                ? LocalDate.of(9999, 12, 31) : request.validUntil();
        if (recurrenceRepository
                .existsByProviderIdAndActiveTrueAndDayOfWeekAndStartTimeLessThanAndEndTimeGreaterThanAndValidFromLessThanEqualAndValidUntilGreaterThanEqual(
                        providerId, request.dayOfWeek(), request.endTime(), request.startTime(),
                        validUntil, request.validFrom())) {
            throw new IllegalArgumentException("Weekly schedule patterns cannot overlap");
        }

        SlotRecurrence recurrence = new SlotRecurrence();
        recurrence.setProvider(provider);
        recurrence.setDayOfWeek(request.dayOfWeek());
        recurrence.setStartTime(request.startTime());
        recurrence.setEndTime(request.endTime());
        recurrence.setCapacity(request.capacity());
        recurrence.setValidFrom(request.validFrom());
        recurrence.setValidUntil(validUntil);
        recurrence.setActive(true);

        SlotRecurrence saved = recurrenceRepository.save(recurrence);
        recordAudit(actor, provider, "SLOT_RECURRENCE_CREATED", saved.getId(),
                Map.of("dayOfWeek", saved.getDayOfWeek(),
                        "startTime", saved.getStartTime(),
                        "endTime", saved.getEndTime(),
                        "validFrom", saved.getValidFrom(),
                        "validUntil", saved.getValidUntil()));
        generateSlotsForProvider(provider, actor, LocalDate.now(), LocalDate.now().plusMonths(3));
        return saved.getId();
    }

    @Transactional(readOnly = true)
    public List<RecurrenceView> listRecurrences(Long providerId, String username) {
        AppUser actor = currentUserService.require(username);
        availabilityService.requireManagedProvider(actor, providerId);
        return recurrenceRepository.findByProviderIdOrderByDayOfWeekAscStartTimeAsc(providerId).stream()
                .map(RecurrenceView::from)
                .toList();
    }

    public void deleteRecurrence(Long providerId, Long recurrenceId, String username) {
        setRecurrenceActive(providerId, recurrenceId, username, false);
    }

    public void setRecurrenceActive(Long providerId, Long recurrenceId, String username, boolean active) {
        AppUser actor = currentUserService.require(username);
        Provider provider = availabilityService.lockManagedProvider(actor, providerId);
        SlotRecurrence recurrence = recurrenceRepository.findById(recurrenceId)
                .orElseThrow(() -> new IllegalArgumentException("Working schedule not found"));
        if (!Objects.equals(recurrence.getProvider().getId(), provider.getId())) {
            throw new IllegalArgumentException("Working schedule does not belong to provider");
        }
        if (recurrence.isActive() == active) return;
        if (!active && slotRepository.findByRecurrenceIdAndStartTimeGreaterThanEqual(
                        recurrenceId, LocalDateTime.now()).stream().anyMatch(slot -> slot.getBookedCount() > 0)) {
            throw new IllegalStateException(
                    "Resolve pending or confirmed appointments before deactivating this working schedule");
        }
        recurrence.setActive(active);
        recurrenceRepository.save(recurrence);
        recordAudit(actor, provider, active ? "WORKING_SCHEDULE_ACTIVATED" : "WORKING_SCHEDULE_DEACTIVATED",
                recurrence.getId(), Map.of("active", active));
        if (active) generateSlotsForProvider(provider, actor, LocalDate.now(), LocalDate.now().plusMonths(3));
    }

    /**
     * Materialises every occurrence of the provider's weekly patterns in the
     * inclusive date range. Existing slots for the exact time are left intact.
     */
    public List<SlotResponse> generateSlots(Long providerId, String username,
                                            LocalDate from, LocalDate to) {
        AppUser actor = currentUserService.require(username);
        Provider provider = availabilityService.lockManagedProvider(actor, providerId);
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Valid from and to dates are required");
        }

        return generateSlotsForProvider(provider, actor, from, to);
    }

    @Transactional
    public void materializeFutureSlots(Long providerId, LocalDate from, LocalDate to) {
        Provider provider = providerRepository.findByIdForUpdate(providerId).orElse(null);
        if (provider == null || !provider.isActive()
                || provider.getLifecycleStatus() != com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE
                || (provider.getInstitution() != null && !provider.getInstitution().getStatus().isOperational())) {
            return;
        }
        generateSlotsForProvider(provider, null, from, to);
    }

    private List<SlotResponse> generateSlotsForProvider(Provider provider, AppUser actor,
                                                        LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) return List.of();
        Long providerId = provider.getId();

        List<SlotRecurrence> recurrences = recurrenceRepository.findByProviderIdForUpdate(providerId);
        List<AvailabilitySlot> generated = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            int dayOfWeek = date.getDayOfWeek().getValue();
            for (SlotRecurrence recurrence : recurrences) {
                if (!recurrence.isActive()
                        || !Objects.equals(recurrence.getDayOfWeek(), dayOfWeek)
                        || date.isBefore(recurrence.getValidFrom())
                        || date.isAfter(recurrence.getValidUntil())) {
                    continue;
                }
                LocalDateTime start = date.atTime(recurrence.getStartTime());
                LocalDateTime end = date.atTime(recurrence.getEndTime());
                if (!end.isAfter(start) || !start.isAfter(now)
                        || availabilityService.isBlockedPeriod(providerId, start, end)
                        || slotRepository.existsByProviderIdAndStartTimeAndEndTime(
                                providerId, start, end)) {
                    continue;
                }
                if (slotRepository.existsByProviderIdAndStartTimeLessThanAndEndTimeGreaterThan(
                        providerId, end, start)) {
                    throw new IllegalArgumentException(
                            "Generated schedule would overlap an existing availability slot");
                }

                AvailabilitySlot slot = new AvailabilitySlot();
                slot.setProvider(provider);
                slot.setRecurrence(recurrence);
                slot.setStartTime(start);
                slot.setEndTime(end);
                slot.setCapacity(recurrence.getCapacity());
                slot.setBookedCount(0);
                slot.setBlocked(false);

                AvailabilitySlot saved = slotRepository.save(slot);
                generated.add(saved);
                if (provider.getInstitution() == null) {
                    auditService.record(actor, "RECURRENCE_SLOTS_GENERATED",
                            "AVAILABILITY_SLOT", saved.getId());
                } else {
                    auditService.recordInstitution(actor, provider.getInstitution(),
                            "RECURRENCE_SLOTS_GENERATED", "AVAILABILITY_SLOT", saved.getId(),
                            Map.of("providerId", provider.getId(), "startTime", start, "endTime", end));
                }
            }
        }
        return generated.stream().map(this::toView).toList();
    }

    private void validate(RecurrenceRequest request) {
        if (request.dayOfWeek() == null || request.dayOfWeek() < 1 || request.dayOfWeek() > 7) {
            throw new IllegalArgumentException("Day of week must be between 1 and 7");
        }
        if (request.startTime() == null || request.endTime() == null
                || !request.endTime().isAfter(request.startTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }
        if (request.capacity() == null || request.capacity() < 1) {
            throw new IllegalArgumentException("Capacity must be at least 1");
        }
        if (request.validFrom() == null || (request.validUntil() != null
                && request.validUntil().isBefore(request.validFrom()))) {
            throw new IllegalArgumentException("Valid until must not be before valid from");
        }
    }

    private SlotResponse toView(AvailabilitySlot slot) {
        return new SlotResponse(
                slot.getId(),
                slot.getProvider().getId(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getCapacity(),
                slot.getBookedCount(),
                slot.isBlocked(),
                slot.isBlocked()
        );
    }

    private void recordAudit(AppUser actor, Provider provider, String action,
                             Long recurrenceId, Map<String, ?> details) {
        if (provider.getInstitution() == null) {
            auditService.record(actor, action, "SLOT_RECURRENCE", recurrenceId);
        } else {
            auditService.recordInstitution(actor, provider.getInstitution(), action,
                    "SLOT_RECURRENCE", recurrenceId, details);
        }
    }
}
