package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.ProviderBlockedDateRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.web.dto.SlotRequest;
import com.example.conversationHub.web.dto.SlotResponse;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional
public class AvailabilityService {

    private final AvailabilitySlotRepository slotRepository;
    private final ProviderBlockedDateRepository blockedDateRepository;
    private final ProviderRepository providerRepository;
    private final CurrentUserService currentUserService;
    private final InstitutionAccessService accessService;
    private final AuditService auditService;

    public AvailabilityService(AvailabilitySlotRepository slotRepository,
                               ProviderBlockedDateRepository blockedDateRepository,
                               ProviderRepository providerRepository,
                               CurrentUserService currentUserService,
                               InstitutionAccessService accessService,
                               AuditService auditService) {
        this.slotRepository = slotRepository;
        this.blockedDateRepository = blockedDateRepository;
        this.providerRepository = providerRepository;
        this.currentUserService = currentUserService;
        this.accessService = accessService;
        this.auditService = auditService;
    }

    public Long createSlot(Long providerId, String username, SlotRequest request) {
        AppUser actor = currentUserService.require(username);
        Provider provider = lockManagedProvider(actor, providerId);
        validateSlotRequest(providerId, request, null);

        AvailabilitySlot slot = new AvailabilitySlot();
        apply(slot, request);
        slot.setProvider(provider);
        slot.setBookedCount(0);

        AvailabilitySlot saved = slotRepository.save(slot);
        recordSlotAudit(actor, provider, "SLOT_CREATED", saved);
        return saved.getId();
    }

    public void updateSlot(Long providerId, Long slotId, String username, SlotRequest request) {
        AppUser actor = currentUserService.require(username);
        Provider provider = lockManagedProvider(actor, providerId);
        AvailabilitySlot slot = requireSlotForUpdate(provider, slotId);
        validateSlotRequest(providerId, request, slotId);

        if (request.capacity() < slot.getBookedCount()) {
            throw new IllegalArgumentException("Capacity cannot be less than booked count");
        }
        if (Boolean.TRUE.equals(request.blocked()) && slot.getBookedCount() > 0) {
            throw new IllegalStateException(
                    "A slot with existing appointment requests cannot be blocked");
        }
        if (slot.getBookedCount() > 0
                && (!Objects.equals(slot.getStartTime(), request.startTime())
                || !Objects.equals(slot.getEndTime(), request.endTime()))) {
            throw new IllegalStateException(
                    "A slot with existing appointment requests cannot be moved");
        }

        apply(slot, request);
        slotRepository.save(slot);
        recordSlotAudit(actor, provider, "SLOT_UPDATED", slot);
    }

    public void setBlocked(Long providerId, Long slotId, String username, boolean blocked) {
        AppUser actor = currentUserService.require(username);
        Provider provider = lockManagedProvider(actor, providerId);
        AvailabilitySlot slot = requireSlotForUpdate(provider, slotId);
        if (blocked && slot.getBookedCount() > 0) {
            throw new IllegalStateException(
                    "A slot with existing appointment requests cannot be blocked");
        }
        slot.setBlocked(blocked);
        slotRepository.save(slot);
        recordSlotAudit(actor, provider, blocked ? "SLOT_BLOCKED" : "SLOT_UNBLOCKED", slot);
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> listProviderSlots(Long providerId, String username) {
        AppUser actor = currentUserService.require(username);
        requireManagedProvider(actor, providerId);
        LocalDateTime from = LocalDateTime.now().minusDays(1);
        LocalDateTime to = LocalDateTime.now().plusMonths(6);
        return slotRepository.findByProviderIdAndStartTimeBetween(providerId, from, to).stream()
                .map(this::toView)
                .toList();
    }

    private void validateSlotRequest(Long providerId, SlotRequest request, Long excludedSlotId) {
        if (request.endTime() == null || request.startTime() == null
                || !request.endTime().isAfter(request.startTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }
        // A slot may never be moved into the past, whether created or updated (NFR-3.3).
        if (!request.startTime().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Slot start time must be in the future");
        }
        if (isBlockedPeriod(providerId, request.startTime(), request.endTime())) {
            throw new IllegalArgumentException("Cannot create or move availability into a blocked date or time");
        }
        boolean overlap = excludedSlotId == null
                ? slotRepository.existsByProviderIdAndStartTimeLessThanAndEndTimeGreaterThan(
                        providerId, request.endTime(), request.startTime())
                : slotRepository.existsByProviderIdAndStartTimeLessThanAndEndTimeGreaterThanAndIdNot(
                        providerId, request.endTime(), request.startTime(), excludedSlotId);
        if (overlap) {
            throw new IllegalArgumentException("Availability slots cannot overlap");
        }
    }

    private void apply(AvailabilitySlot slot, SlotRequest request) {
        slot.setStartTime(request.startTime());
        slot.setEndTime(request.endTime());
        slot.setCapacity(request.capacity());
        slot.setBlocked(Boolean.TRUE.equals(request.blocked()));
    }

    private AvailabilitySlot requireSlotForUpdate(Provider provider, Long slotId) {
        AvailabilitySlot slot = slotRepository.findByIdForUpdate(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found"));
        if (!Objects.equals(slot.getProvider().getId(), provider.getId())) {
            throw new IllegalArgumentException("Slot does not belong to provider");
        }
        return slot;
    }

    /**
     * Shared provider-authorisation rule for slots and weekly recurrence rules.
     *
     * <p>A provider may always manage their own availability. Institution staff must hold
     * {@code SCHEDULE_MANAGE_ALL}, or {@code SCHEDULE_MANAGE_ASSIGNED} together with an explicit
     * provider assignment. Main Admin is not granted schedule authority inside institutions.</p>
     */
    public Provider requireManagedProvider(AppUser actor, Long providerId) {
        if (actor.getAccountType() == AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrators cannot manage provider schedules");
        }
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!provider.isActive()
                || provider.getLifecycleStatus()
                != com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE) {
            throw new ForbiddenException("Provider account is not active");
        }
        if (provider.getInstitution() != null
                && !provider.getInstitution().getStatus().isOperational()) {
            throw new ForbiddenException("Institution is not approved");
        }

        if (provider.getUser() != null && Objects.equals(provider.getUser().getId(), actor.getId())) {
            if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
                throw new ForbiddenException("Only independent providers can manage their own availability");
            }
            return provider;
        }

        if (provider.getInstitution() == null) {
            throw new ForbiddenException("You can only manage your own availability");
        }

        Long institutionId = provider.getInstitution().getId();
        InstitutionMembership membership = accessService.findMembership(institutionId, actor.getId());
        if (membership == null || !membership.isActive()) {
            throw new ForbiddenException("Institution access is required");
        }
        var granted = accessService.permissions(membership);
        if (membership.getRole() != null && membership.getRole().isActive()
                && granted.contains(InstitutionPermission.SCHEDULE_MANAGE_ALL)) {
            return provider;
        }
        if (granted.contains(InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)
                && accessService.canAccessProvider(membership, actor, provider)) {
            return provider;
        }
        throw new ForbiddenException("Not authorised to manage this provider's availability");
    }

    public Provider lockManagedProvider(AppUser actor, Long providerId) {
        requireManagedProvider(actor, providerId);
        return providerRepository.findByIdForUpdate(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
    }

    public boolean isBlockedPeriod(Long providerId, LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) return false;
        return blockedDateRepository
                .findByProviderIdAndBlockedDateBetweenOrderByBlockedDateAscStartTimeAsc(
                        providerId, startTime.toLocalDate(), endTime.toLocalDate())
                .stream()
                .anyMatch(blocked -> {
                    LocalDateTime blockedStart = blocked.getBlockedDate().atTime(blocked.getStartTime());
                    LocalDateTime blockedEnd = blocked.getBlockedDate().atTime(blocked.getEndTime());
                    return blockedStart.isBefore(endTime) && blockedEnd.isAfter(startTime);
                });
    }

    private void recordSlotAudit(AppUser actor, Provider provider, String action,
                                 AvailabilitySlot slot) {
        if (provider.getInstitution() == null) {
            auditService.record(actor, action, "AVAILABILITY_SLOT", slot.getId());
            return;
        }
        auditService.recordInstitution(actor, provider.getInstitution(), action,
                "AVAILABILITY_SLOT", slot.getId(),
                Map.of("providerId", provider.getId(),
                        "startTime", slot.getStartTime(),
                        "endTime", slot.getEndTime(),
                        "capacity", slot.getCapacity(),
                        "blocked", slot.isBlocked()));
    }

    private SlotResponse toView(AvailabilitySlot slot) {
        boolean unavailable = slot.isBlocked()
                || (slot.getRecurrence() != null && !slot.getRecurrence().isActive())
                || isBlockedPeriod(slot.getProvider().getId(), slot.getStartTime(), slot.getEndTime());
        return new SlotResponse(
                slot.getId(),
                slot.getProvider().getId(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getCapacity(),
                slot.getBookedCount(),
                unavailable,
                slot.isBlocked()
        );
    }
}
