package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AuditLog;
import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.Booking;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ProviderServiceOffering;
import com.example.conversationHub.domain.RescheduleRequest;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.BookingStatus;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.AuditLogRepository;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.ProviderBlockedDateRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ProviderServiceOfferingRepository;
import com.example.conversationHub.repository.RescheduleRequestRepository;
import com.example.conversationHub.web.dto.BookingView;
import com.example.conversationHub.web.dto.InstitutionBookingActionView;
import com.example.conversationHub.web.dto.CancelRequest;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.DecisionRequest;
import com.example.conversationHub.web.dto.RescheduleRequestDto;
import com.example.conversationHub.web.exception.BookingExpiredException;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional(noRollbackFor = BookingExpiredException.class)
public class BookingService {

    private final BookingRepository bookingRepository;
    private final AppUserRepository userRepository;
    private final ProviderRepository providerRepository;
    private final ProviderServiceOfferingRepository offeringRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final AuditLogRepository auditLogRepository;
    private final NotificationService notificationService;
    private final RescheduleRequestRepository rescheduleRequestRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final ProviderBlockedDateRepository blockedDateRepository;
    private final InstitutionAccessService accessService;

    public BookingService(BookingRepository bookingRepository,
                          AppUserRepository userRepository,
                          ProviderRepository providerRepository,
                          ProviderServiceOfferingRepository offeringRepository,
                          AvailabilitySlotRepository slotRepository,
                          AuditLogRepository auditLogRepository,
                          NotificationService notificationService,
                          RescheduleRequestRepository rescheduleRequestRepository,
                          InstitutionMembershipRepository membershipRepository,
                          ProviderBlockedDateRepository blockedDateRepository,
                          InstitutionAccessService accessService) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.providerRepository = providerRepository;
        this.offeringRepository = offeringRepository;
        this.slotRepository = slotRepository;
        this.auditLogRepository = auditLogRepository;
        this.notificationService = notificationService;
        this.rescheduleRequestRepository = rescheduleRequestRepository;
        this.membershipRepository = membershipRepository;
        this.blockedDateRepository = blockedDateRepository;
        this.accessService = accessService;
    }

    public Long requestBooking(String username, CreateBookingRequest request) {
        AppUser seeker = currentUser(username);
        if (seeker.getAccountType() != AccountType.SEEKER) {
            throw new IllegalArgumentException("Only seeker accounts can request appointments");
        }
        if (!seeker.isActive()) {
            throw new IllegalArgumentException("This account is not active");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime restrictedUntil = seeker.getBookingRestrictedUntil();
        if (restrictedUntil != null && restrictedUntil.isAfter(now)) {
            throw new IllegalArgumentException(
                    "Booking is temporarily restricted until " + restrictedUntil);
        }

        Provider provider = providerRepository.findByIdForUpdate(request.providerId())
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!provider.isActive() || !provider.isPublished()
                || provider.getLifecycleStatus() != com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE) {
            throw new IllegalArgumentException("Provider is not available for bookings");
        }
        BookingServiceSelection selectedService = resolveBookingService(provider, request.offeringId());
        if (provider.getInstitution() != null
                && !provider.getInstitution().getStatus().isOperational()) {
            throw new IllegalArgumentException("Provider institution is not approved");
        }

        AvailabilitySlot slot = slotRepository.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> new IllegalArgumentException("Slot not found"));
        validateSlotForRequest(slot, provider, now);

        // Hold the slot at request time so capacity cannot be exceeded by concurrent requests.
        slot.setBookedCount(slot.getBookedCount() + 1);
        slotRepository.save(slot);

        Booking booking = new Booking();
        booking.setSeeker(seeker);
        booking.setProvider(provider);
        booking.setService(selectedService.catalogueService());
        booking.setProviderOffering(selectedService.offering());
        booking.setSlot(slot);
        booking.setStatus(BookingStatus.PENDING);
        booking.setCapacityHeld(true);
        booking.setBookingForOther(request.bookingForOther());
        booking.setAttendeeName(request.bookingForOther() ? request.attendeeName() : null);
        booking.setRelationship(request.bookingForOther() ? request.relationship() : null);
        booking.setMessage(request.message());
        booking.setResponseDeadlineHours(provider.getResponseDeadlineHours());
        booking.setCancellationRule(provider.getCancellationRule());
        booking.setExpiresAt(now.plusHours(provider.getResponseDeadlineHours()));

        Booking saved = bookingRepository.save(booking);
        notificationService.notify(seeker, saved, "booking.requested");
        notifyDeciders(provider, saved);
        auditBooking(seeker, "BOOKING_REQUESTED", "BOOKING", saved.getId(), saved);
        return saved.getId();
    }

    private BookingServiceSelection resolveBookingService(Provider provider, Long offeringId) {
        ServiceEntity catalogueService = provider.getService();
        if (catalogueService != null && !catalogueService.isActive()) {
            throw new IllegalStateException("This service is not currently active");
        }

        if (offeringId != null) {
            ProviderServiceOffering offering = offeringRepository.findByIdAndProviderId(
                            offeringId, provider.getId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Selected service offering does not belong to this provider"));
            if (!offering.isActive()) {
                throw new IllegalArgumentException("Selected service offering is not currently active");
            }
            ServiceEntity offeredBase = offering.getBaseService();
            if (offeredBase != null && !offeredBase.isActive()) offeredBase = null;
            return new BookingServiceSelection(offeredBase != null ? offeredBase : catalogueService, offering);
        }

        if (catalogueService != null) return new BookingServiceSelection(catalogueService, null);

        List<ProviderServiceOffering> activeOfferings = offeringRepository
                .findByProviderIdAndActiveTrueOrderByNameAsc(provider.getId());
        if (activeOfferings.size() == 1) {
            ProviderServiceOffering offering = activeOfferings.get(0);
            ServiceEntity offeredBase = offering.getBaseService();
            if (offeredBase != null && !offeredBase.isActive()) offeredBase = null;
            return new BookingServiceSelection(offeredBase, offering);
        }
        if (activeOfferings.size() > 1) {
            throw new IllegalArgumentException("Choose an active service offering before requesting an appointment");
        }
        throw new IllegalArgumentException("This service is not currently active");
    }

    private record BookingServiceSelection(ServiceEntity catalogueService,
                                           ProviderServiceOffering offering) { }

    public void approve(Long bookingId, String username, DecisionRequest decision) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        AppUser approver = requireDecider(username, booking);
        ensurePendingAndNotExpired(booking, approver);
        validateSlotForApproval(booking);

        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setDecidedAt(LocalDateTime.now());
        booking.setDecisionReason(decision == null ? null : decision.reason());
        bookingRepository.save(booking);

        notificationService.notify(booking.getSeeker(), booking, "booking.approved");
        auditBooking(approver, "BOOKING_APPROVED", "BOOKING", booking.getId(), booking);
    }

    public void reject(Long bookingId, String username, DecisionRequest decision) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        AppUser approver = requireDecider(username, booking);
        ensurePendingAndNotExpired(booking, approver);

        releaseSlot(booking);
        booking.setStatus(BookingStatus.REJECTED);
        booking.setDecidedAt(LocalDateTime.now());
        booking.setDecisionReason(decision == null ? null : decision.reason());
        bookingRepository.save(booking);

        notificationService.notify(booking.getSeeker(), booking, "booking.rejected");
        auditBooking(approver, "BOOKING_REJECTED", "BOOKING", booking.getId(), booking);
    }

    public void withdraw(Long bookingId, String username) {
        AppUser seeker = currentUser(username);
        requireAccountType(seeker, AccountType.SEEKER, "Only seeker accounts can withdraw bookings");
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (!Objects.equals(booking.getSeeker().getId(), seeker.getId())) {
            throw new ForbiddenException("This booking does not belong to you");
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new IllegalArgumentException("Only pending requests can be withdrawn");
        }

        releaseSlot(booking);
        LocalDateTime now = LocalDateTime.now();
        booking.setStatus(BookingStatus.WITHDRAWN);
        booking.setWithdrawnAt(now);
        booking.setDecidedAt(now);
        bookingRepository.save(booking);

        notificationService.notify(seeker, booking, "booking.withdrawn");
        auditBooking(seeker, "BOOKING_WITHDRAWN", "BOOKING", booking.getId(), booking);
    }

    public void cancelBySeeker(Long bookingId, String username, CancelRequest request) {
        AppUser seeker = currentUser(username);
        requireAccountType(seeker, AccountType.SEEKER, "Only seeker accounts can cancel bookings");
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (!Objects.equals(booking.getSeeker().getId(), seeker.getId())) {
            throw new ForbiddenException("This booking does not belong to you");
        }
        cancel(booking, seeker, request == null ? null : request.reason(), false);
    }

    public void cancelByStaff(Long bookingId, String username, CancelRequest request) {
        AppUser actor = currentUser(username);
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (!canCancel(actor, booking.getProvider())) {
            throw new ForbiddenException("Not authorised to cancel this booking");
        }
        ensureNotSelf(actor, booking);
        cancel(booking, actor, request == null ? null : request.reason(), true);
    }

    public void complete(Long bookingId, String username) {
        AppUser actor = currentUser(username);
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (!canDecide(actor, booking.getProvider())) {
            throw new ForbiddenException("Not authorised to complete this booking");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalArgumentException("Only confirmed bookings can be completed");
        }
        if (booking.getSlot().getEndTime().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Appointment time has not passed");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        booking.setDecidedAt(LocalDateTime.now());
        bookingRepository.save(booking);
        releasePendingReschedules(booking);
        notificationService.notify(booking.getSeeker(), booking, "booking.completed");
        auditBooking(actor, "BOOKING_COMPLETED", "BOOKING", booking.getId(), booking);
    }

    public void markNoShow(Long bookingId, String username) {
        AppUser actor = currentUser(username);
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (!canDecide(actor, booking.getProvider())) {
            throw new ForbiddenException("Not authorised to mark this booking");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalArgumentException("Only confirmed bookings can be marked as no-show");
        }
        if (booking.getSlot().getEndTime().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Appointment time has not passed");
        }

        booking.setStatus(BookingStatus.NO_SHOW);
        booking.setDecidedAt(LocalDateTime.now());
        bookingRepository.save(booking);
        releasePendingReschedules(booking);
        restrictSeeker(booking);
        notificationService.notify(booking.getSeeker(), booking, "booking.no_show");
        auditBooking(actor, "BOOKING_NO_SHOW", "BOOKING", booking.getId(), booking);
    }

    public int expirePendingBookings() {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> expiring = bookingRepository.findExpiringForUpdate(now, BookingStatus.PENDING);
        int expired = 0;
        for (Booking booking : expiring) {
            // The pessimistic lock is held; re-check the status before acting.
            if (booking.getStatus() == BookingStatus.PENDING
                    && !booking.getExpiresAt().isAfter(now)) {
                expire(booking, null);
                expired++;
            }
        }
        return expired;
    }

    public Long requestReschedule(Long bookingId, String username, RescheduleRequestDto request) {
        AppUser seeker = currentUser(username);
        requireAccountType(seeker, AccountType.SEEKER, "Only seeker accounts can request rescheduling");
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (!Objects.equals(booking.getSeeker().getId(), seeker.getId())) {
            throw new IllegalArgumentException("This booking does not belong to you");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalArgumentException("Only confirmed bookings can be rescheduled");
        }
        if (rescheduleRequestRepository.existsByBookingIdAndStatus(
                bookingId, RescheduleRequest.RescheduleStatus.PENDING)) {
            throw new IllegalArgumentException("A reschedule request is already pending");
        }
        if (request == null || request.newSlotId() == null) {
            throw new IllegalArgumentException("New slot is required");
        }

        AvailabilitySlot newSlot = slotRepository.findByIdForUpdate(request.newSlotId())
                .orElseThrow(() -> new IllegalArgumentException("Slot not found"));
        if (Objects.equals(newSlot.getId(), booking.getSlot().getId())) {
            throw new IllegalArgumentException("Choose a different slot");
        }
        validateSlotForRequest(newSlot, booking.getProvider(), LocalDateTime.now());

        newSlot.setBookedCount(newSlot.getBookedCount() + 1);
        slotRepository.save(newSlot);

        RescheduleRequest reschedule = new RescheduleRequest();
        reschedule.setBooking(booking);
        reschedule.setNewSlot(newSlot);
        reschedule.setStatus(RescheduleRequest.RescheduleStatus.PENDING);
        reschedule.setReason(request.reason());
        reschedule.setCapacityHeld(true);

        RescheduleRequest saved = rescheduleRequestRepository.save(reschedule);
        notificationService.notify(seeker, booking, "booking.reschedule_requested");
        notifyDeciders(booking.getProvider(), booking, "booking.reschedule_requested");
        auditBooking(seeker, "BOOKING_RESCHEDULE_REQUESTED",
                "RESCHEDULE_REQUEST", saved.getId(), booking);
        return saved.getId();
    }

    @Transactional(readOnly = true)
    public List<RescheduleRequestDto> myReschedules(String username) {
        AppUser seeker = currentUser(username);
        requireAccountType(seeker, AccountType.SEEKER, "Only seeker accounts can view their reschedules");
        return rescheduleRequestRepository
                .findByBooking_Seeker_IdOrderByRequestedAtDesc(seeker.getId()).stream()
                .map(RescheduleRequestDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RescheduleRequestDto> pendingReschedules(String username) {
        AppUser actor = currentUser(username);
        if (accessService.isMainAdmin(actor)) {
            throw new ForbiddenException("Main Admin cannot manage institution appointments");
        }
        Set<Long> providerIds = new HashSet<>();
        providerRepository.findByUserId(actor.getId()).ifPresent(ownProvider -> {
            if (ownProvider.getInstitution() == null) {
                providerIds.add(ownProvider.getId());
            }
        });
        membershipRepository.findByUser_IdAndActiveTrue(actor.getId()).stream()
                .filter(accessService::isUsableMembership)
                .flatMap(membership -> providerRepository.findByInstitution_Id(
                        membership.getInstitution().getId()).stream())
                .filter(provider -> canCancel(actor, provider))
                .map(Provider::getId)
                .forEach(providerIds::add);
        if (providerIds.isEmpty()) {
            return List.of();
        }
        return rescheduleRequestRepository.findTop200ByBooking_Provider_IdInAndStatusOrderByRequestedAtAsc(
                        List.copyOf(providerIds), RescheduleRequest.RescheduleStatus.PENDING).stream()
                .map(RescheduleRequestDto::from)
                .toList();
    }

    public void approveReschedule(Long rescheduleId, String username, DecisionRequest decision) {
        RescheduleRequest reschedule = requirePendingReschedule(rescheduleId);
        Booking booking = bookingRepository.findByIdForUpdate(reschedule.getBooking().getId())
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        AppUser decider = requireRescheduleAuthorizer(username, booking);
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalArgumentException("Booking is no longer confirmed");
        }
        // Same slot revalidation as a normal decision, applied to the proposed slot.
        validateSlotForApproval(reschedule.getNewSlot().getId(),
                reschedule.isCapacityHeld() ? 1 : 0, booking.getProvider().getId());

        // The old hold is released exactly once; the hold on the new slot stays with the booking.
        releaseSlot(booking);
        booking.setSlot(reschedule.getNewSlot());
        booking.setCapacityHeld(true);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setDecidedAt(LocalDateTime.now());
        booking.setDecisionReason(decision == null ? null : decision.reason());
        bookingRepository.save(booking);

        reschedule.setStatus(RescheduleRequest.RescheduleStatus.APPROVED);
        reschedule.setCapacityHeld(false);
        reschedule.setDecidedAt(LocalDateTime.now());
        reschedule.setDecisionReason(decision == null ? null : decision.reason());
        rescheduleRequestRepository.save(reschedule);

        notificationService.notify(booking.getSeeker(), booking, "booking.rescheduled");
        auditBooking(decider, "BOOKING_RESCHEDULE_APPROVED",
                "RESCHEDULE_REQUEST", reschedule.getId(), booking);
    }

    public void rejectReschedule(Long rescheduleId, String username, DecisionRequest decision) {
        RescheduleRequest reschedule = requirePendingReschedule(rescheduleId);
        Booking booking = bookingRepository.findByIdForUpdate(reschedule.getBooking().getId())
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        AppUser decider = requireRescheduleAuthorizer(username, booking);

        releaseSlot(reschedule);
        reschedule.setStatus(RescheduleRequest.RescheduleStatus.REJECTED);
        reschedule.setDecidedAt(LocalDateTime.now());
        reschedule.setDecisionReason(decision == null ? null : decision.reason());
        rescheduleRequestRepository.save(reschedule);

        notificationService.notify(booking.getSeeker(), booking, "booking.reschedule_rejected");
        auditBooking(decider, "BOOKING_RESCHEDULE_REJECTED",
                "RESCHEDULE_REQUEST", reschedule.getId(), booking);
    }

    @Transactional(readOnly = true)
    public List<BookingView> myBookings(String username) {
        AppUser seeker = currentUser(username);
        requireAccountType(seeker, AccountType.SEEKER, "Only seeker accounts can view seeker bookings");
        return bookingRepository.findBySeekerId(seeker.getId()).stream()
                .map(booking -> toView(booking, seeker))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingView> providerBookings(String username) {
        AppUser user = currentUser(username);
        requireProviderAccount(user);
        Provider provider = providerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        return bookingRepository.findByProviderId(provider.getId()).stream()
                .map(booking -> toView(booking, user))
                .toList();
    }

    /**
     * Bookings visible to the caller. Main Admin keeps read-only platform visibility; institution
     * staff only see bookings for providers their role may access (FR-2.10, FR-7.5).
     */
    @Transactional(readOnly = true)
    public List<BookingView> institutionBookings(String username) {
        AppUser user = currentUser(username);
        if (accessService.isMainAdmin(user)) {
            throw new ForbiddenException("Main administrators cannot access appointment records");
        }

        Map<Long, Booking> visible = new LinkedHashMap<>();
        boolean hasViewPermission = false;
        for (InstitutionMembership membership : accessService.activeMemberships(user)) {
            if (!accessService.isUsableMembership(membership)) {
                continue;
            }
            Set<InstitutionPermission> granted = accessService.permissions(membership);
            if (!granted.contains(InstitutionPermission.BOOKING_VIEW)) {
                continue;
            }
            hasViewPermission = true;
            Long institutionId = membership.getInstitution().getId();
            for (Booking booking : bookingRepository.findByProvider_Institution_Id(institutionId)) {
                if (accessService.canAccessProvider(membership, user, booking.getProvider())) {
                    visible.putIfAbsent(booking.getId(), booking);
                }
            }
        }

        if (!hasViewPermission) {
            throw new ForbiddenException("Appointment view permission is required");
        }
        return visible.values().stream().map(booking -> toView(booking, user)).toList();
    }

    /**
     * Returns only the fields needed for permitted institution actions. This endpoint deliberately
     * does not imply BOOKING_VIEW and never includes seeker identity, attendee, message, or reasons.
     */
    @Transactional(readOnly = true)
    public List<InstitutionBookingActionView> institutionActionBookings(String username) {
        AppUser user = currentUser(username);
        if (accessService.isMainAdmin(user)) {
            throw new ForbiddenException("Main administrators cannot access appointment records");
        }

        Map<Long, InstitutionBookingActionView> visible = new LinkedHashMap<>();
        boolean hasActionPermission = false;
        for (InstitutionMembership membership : accessService.activeMemberships(user)) {
            if (!accessService.isUsableMembership(membership)) {
                continue;
            }
            Set<InstitutionPermission> granted = accessService.permissions(membership);
            boolean mayDecide = granted.contains(InstitutionPermission.BOOKING_DECIDE);
            boolean mayCancel = granted.contains(InstitutionPermission.BOOKING_CANCEL);
            if (!mayDecide && !mayCancel) {
                continue;
            }
            hasActionPermission = true;
            Long institutionId = membership.getInstitution().getId();
            for (Booking booking : bookingRepository.findByProvider_Institution_Id(institutionId)) {
                if (isSelfBooking(user, booking)
                        || !accessService.canAccessProvider(membership, user, booking.getProvider())) {
                    continue;
                }
                boolean decideThis = mayDecide
                        && (booking.getStatus() == BookingStatus.PENDING
                        || booking.getStatus() == BookingStatus.CONFIRMED);
                boolean cancelThis = mayCancel && booking.getStatus() == BookingStatus.CONFIRMED;
                if (decideThis || cancelThis) {
                    visible.putIfAbsent(booking.getId(),
                            InstitutionBookingActionView.from(booking, decideThis, cancelThis));
                }
            }
        }
        if (!hasActionPermission) {
            throw new ForbiddenException("Appointment action permission is required");
        }
        return List.copyOf(visible.values());
    }

    @Transactional(readOnly = true)
    public BookingView getBooking(Long bookingId, String username) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        AppUser user = currentUser(username);
        if (accessService.isMainAdmin(user)) {
            throw new ForbiddenException("Main administrators cannot access appointment records");
        }
        boolean owner = Objects.equals(booking.getSeeker().getId(), user.getId());
        boolean ownProvider = user.getProvider() != null
                && Objects.equals(user.getProvider().getId(), booking.getProvider().getId());
        if (ownProvider && booking.getProvider().getInstitution() != null) {
            ownProvider = canView(user, booking.getProvider());
        }
        if (!owner && !ownProvider && !canView(user, booking.getProvider())) {
            throw new ForbiddenException("Not authorised to view this booking");
        }
        return toView(booking, user);
    }

    /**
     * Bookings the caller is actually allowed to decide, so the UI never offers decision actions
     * for roles or providers outside their assignment (FR-2.9, FR-2.10).
     */
    @Transactional(readOnly = true)
    public Set<Long> decidableBookingIds(String username) {
        AppUser actor = currentUser(username);
        Set<Long> ids = new HashSet<>();
        if (accessService.isMainAdmin(actor)) {
            return ids;
        }

        providerRepository.findByUserId(actor.getId()).ifPresent(ownProvider -> {
            if (ownProvider.getInstitution() == null) {
                bookingRepository.findByProviderId(ownProvider.getId()).stream()
                        .filter(booking -> !isSelfBooking(actor, booking))
                        .forEach(booking -> ids.add(booking.getId()));
            }
        });

        for (InstitutionMembership membership : accessService.activeMemberships(actor)) {
            if (!accessService.isUsableMembership(membership)) {
                continue;
            }
            if (!accessService.permissions(membership).contains(InstitutionPermission.BOOKING_DECIDE)) {
                continue;
            }
            Long institutionId = membership.getInstitution().getId();
            for (Booking booking : bookingRepository.findByProvider_Institution_Id(institutionId)) {
                if (!isSelfBooking(actor, booking)
                        && accessService.canAccessProvider(membership, actor, booking.getProvider())) {
                    ids.add(booking.getId());
                }
            }
        }
        return ids;
    }

    /**
     * Seeker contact details and the request message are limited to the seeker, their provider,
     * the assigned approver, and Main Admin's documented read-only platform oversight.
     */
    private BookingView toView(Booking booking, AppUser actor) {
        boolean owner = Objects.equals(booking.getSeeker().getId(), actor.getId());
        boolean ownProvider = actor.getProvider() != null
                && Objects.equals(actor.getProvider().getId(), booking.getProvider().getId());
        boolean showContact = owner || ownProvider
                || canDecide(actor, booking.getProvider());
        return BookingView.from(booking, showContact);
    }

    private void cancel(Booking booking, AppUser actor, String reason, boolean staff) {
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalArgumentException("Only confirmed bookings can be cancelled");
        }
        boolean afterCutoff = isAfterCancellationCutoff(booking);
        if (staff && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A cancellation reason is required");
        }
        if (!staff && afterCutoff) {
            throw new IllegalArgumentException(
                    "Cancellation cutoff has passed; ask the provider or staff to cancel");
        }

        releaseSlot(booking);
        releasePendingReschedules(booking);
        LocalDateTime now = LocalDateTime.now();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setDecidedAt(now);
        booking.setCancelledAt(now);
        booking.setDecisionReason(reason);
        bookingRepository.save(booking);

        if (staff) {
            // A cancellation by staff after the cutoff has the same consequence as a no-show.
            if (afterCutoff) {
                restrictSeeker(booking);
            }
            notificationService.notify(booking.getSeeker(), booking, "booking.cancelled_by_provider");
        } else {
            notificationService.notify(booking.getSeeker(), booking, "booking.cancelled");
        }
        auditBooking(actor, "BOOKING_CANCELLED", "BOOKING", booking.getId(), booking);
    }

    private void expire(Booking booking, AppUser actor) {
        if (booking.getStatus() != BookingStatus.PENDING) {
            return;
        }
        releaseSlot(booking);
        LocalDateTime now = LocalDateTime.now();
        booking.setStatus(BookingStatus.EXPIRED);
        booking.setDecidedAt(now);
        booking.setExpiredAt(now);
        booking.setDecisionReason("Response deadline passed");
        bookingRepository.save(booking);
        notificationService.notify(booking.getSeeker(), booking, "booking.expired");
        auditBooking(actor, actor == null ? "SYSTEM_BOOKING_EXPIRED" : "BOOKING_EXPIRED",
                "BOOKING", booking.getId(), booking);
    }

    private void ensurePendingAndNotExpired(Booking booking, AppUser actor) {
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new IllegalArgumentException("Booking is not pending");
        }
        if (!booking.getExpiresAt().isAfter(LocalDateTime.now())) {
            expire(booking, actor);
            throw new BookingExpiredException("Booking request has expired");
        }
    }

    private RescheduleRequest requirePendingReschedule(Long rescheduleId) {
        RescheduleRequest reschedule = rescheduleRequestRepository.findByIdForUpdate(rescheduleId)
                .orElseThrow(() -> new IllegalArgumentException("Reschedule request not found"));
        if (reschedule.getStatus() != RescheduleRequest.RescheduleStatus.PENDING) {
            throw new IllegalArgumentException("Reschedule request is not pending");
        }
        return reschedule;
    }

    private AppUser requireDecider(String username, Booking booking) {
        AppUser actor = currentUser(username);
        // FR-2.9 is checked before role-based rules so a requester can never decide
        // their own booking, even if their role has since been changed.
        ensureNotSelf(actor, booking);
        if (!canDecide(actor, booking.getProvider())) {
            throw new ForbiddenException("Not authorised to decide this booking");
        }
        return actor;
    }

    private AppUser requireRescheduleAuthorizer(String username, Booking booking) {
        AppUser actor = currentUser(username);
        ensureNotSelf(actor, booking);
        if (!canCancel(actor, booking.getProvider())) {
            throw new ForbiddenException("Not authorised to manage rescheduling for this booking");
        }
        return actor;
    }

    /**
     * FR-2.9: identity may be expressed through a changed role/account, but a
     * person must never decide a request that they submitted themselves.
     */
    private void ensureNotSelf(AppUser actor, Booking booking) {
        if (isSelfBooking(actor, booking)) {
            throw new ForbiddenException("You cannot decide your own booking request");
        }
    }

    private boolean isSelfBooking(AppUser actor, Booking booking) {
        AppUser seeker = booking.getSeeker();
        if (seeker == null) {
            return false;
        }
        return Objects.equals(actor.getId(), seeker.getId())
                || (actor.getPhone() != null && actor.getPhone().equalsIgnoreCase(seeker.getPhone()))
                || (actor.getEmail() != null && actor.getEmail().equalsIgnoreCase(seeker.getEmail()));
    }

    private void notifyDeciders(Provider provider, Booking booking) {
        notifyDeciders(provider, booking, "booking.new_request");
    }

    /**
     * Routes a new request only to people who may actually decide it: the provider for an
     * independent profile, or institution members holding {@code BOOKING_DECIDE} within the
     * provider's scope. Main Admin is intentionally not a decider (FR-7.5, FR-2.8).
     */
    private void notifyDeciders(Provider provider, Booking booking, String messageKey) {
        if (provider.getInstitution() == null) {
            if (provider.getUser() != null) {
                notificationService.notify(provider.getUser(), booking, messageKey);
            }
            return;
        }

        Long institutionId = provider.getInstitution().getId();
        membershipRepository.findByInstitution_IdAndActiveTrue(institutionId).stream()
                .filter(accessService::isUsableMembership)
                .filter(membership -> accessService.hasProviderPermission(
                        institutionId, provider, membership.getUser(),
                        InstitutionPermission.BOOKING_DECIDE))
                .map(InstitutionMembership::getUser)
                .forEach(user -> notificationService.notify(user, booking, messageKey));
    }

    /** Any staff member or provider who may read this provider's bookings. */
    private boolean canView(AppUser actor, Provider provider) {
        return canAct(actor, provider, InstitutionPermission.BOOKING_VIEW);
    }

    /** Approve, reject, complete and no-show are all decision actions. */
    private boolean canDecide(AppUser actor, Provider provider) {
        return canAct(actor, provider, InstitutionPermission.BOOKING_DECIDE);
    }

    /** Cancellation is a separate permission because a role may view without cancelling. */
    private boolean canCancel(AppUser actor, Provider provider) {
        return canAct(actor, provider, InstitutionPermission.BOOKING_CANCEL);
    }

    private boolean canAct(AppUser actor, Provider provider, InstitutionPermission permission) {
        if (accessService.isMainAdmin(actor)) {
            return false;
        }
        if (provider.getInstitution() == null) {
            return provider.getUser() != null
                    && Objects.equals(provider.getUser().getId(), actor.getId());
        }
        Long institutionId = provider.getInstitution().getId();
        return accessService.hasProviderPermission(institutionId, provider, actor, permission);
    }

    private void validateSlotForRequest(AvailabilitySlot slot, Provider provider, LocalDateTime now) {
        if (slot == null) {
            throw new IllegalArgumentException("Slot not found");
        }
        if (!Objects.equals(slot.getProvider().getId(), provider.getId())) {
            throw new IllegalArgumentException("Slot does not belong to the selected provider");
        }
        if (slot.isBlocked()) {
            throw new IllegalArgumentException("Slot is blocked");
        }
        if (slot.getRecurrence() != null && !slot.getRecurrence().isActive()) {
            throw new IllegalArgumentException("This working schedule is inactive");
        }
        if (isBlockedPeriod(provider.getId(), slot.getStartTime(), slot.getEndTime())) {
            throw new IllegalArgumentException("Provider is unavailable during this time");
        }
        if (!slot.getStartTime().isAfter(now)) {
            throw new IllegalArgumentException("Slot is in the past");
        }
        Integer leadTime = provider.getMinLeadTimeHours();
        if (leadTime != null && leadTime > 0 && slot.getStartTime().isBefore(now.plusHours(leadTime))) {
            throw new IllegalArgumentException("Slot does not meet the provider's minimum lead time");
        }
        if (slot.getBookedCount() >= slot.getCapacity()) {
            throw new IllegalArgumentException("Slot is full");
        }
    }

    /**
     * FR-7.11: re-read the slot under a lock at decision time. A pending request
     * already holds one unit of capacity, so that unit is not counted as a
     * conflicting booking here.
     */
    private void validateSlotForApproval(Booking booking) {
        if (booking.getProviderOffering() != null && !booking.getProviderOffering().isActive()) {
            throw new IllegalArgumentException("The selected provider service is no longer active");
        }
        validateSlotForApproval(booking.getSlot().getId(),
                booking.isCapacityHeld() ? 1 : 0, booking.getProvider().getId());
    }

    private void validateSlotForApproval(Long slotId, int ownHold, Long providerId) {
        AvailabilitySlot slot = slotRepository.findByIdForUpdate(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found"));
        if (!Objects.equals(slot.getProvider().getId(), providerId)) {
            throw new IllegalArgumentException("Slot does not belong to the booking's provider");
        }
        if (slot.isBlocked()) {
            throw new IllegalArgumentException("Slot is no longer available");
        }
        if (slot.getRecurrence() != null && !slot.getRecurrence().isActive()) {
            throw new IllegalArgumentException("This working schedule is inactive");
        }
        if (isBlockedPeriod(providerId, slot.getStartTime(), slot.getEndTime())) {
            throw new IllegalArgumentException("Provider is unavailable during this time");
        }
        if (!slot.getStartTime().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Slot is in the past");
        }
        int heldByOther = slot.getBookedCount() - ownHold;
        if (heldByOther >= slot.getCapacity()) {
            throw new IllegalArgumentException("Slot is no longer available");
        }
    }

    private boolean isBlockedPeriod(Long providerId, LocalDateTime startTime, LocalDateTime endTime) {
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

    private boolean isAfterCancellationCutoff(Booking booking) {
        Integer cutoffHours = booking.getProvider().getCancellationCutoffHours();
        int hours = cutoffHours == null ? 0 : cutoffHours;
        LocalDateTime cutoff = booking.getSlot().getStartTime().minusHours(hours);
        return LocalDateTime.now().isAfter(cutoff);
    }

    private void restrictSeeker(Booking booking) {
        Integer restrictionHours = booking.getProvider().getNoShowRestrictionHours();
        int hours = restrictionHours == null ? 0 : restrictionHours;
        if (hours <= 0) {
            return;
        }
        AppUser seeker = booking.getSeeker();
        LocalDateTime until = LocalDateTime.now().plusHours(hours);
        LocalDateTime current = seeker.getBookingRestrictedUntil();
        if (current == null || current.isBefore(until)) {
            seeker.setBookingRestrictedUntil(until);
            userRepository.save(seeker);
        }
    }

    /** Releases the capacity held by a booking, at most once. */
    private void releaseSlot(Booking booking) {
        if (!booking.isCapacityHeld()) {
            return;
        }
        AvailabilitySlot slot = booking.getSlot();
        decrementSlot(slot == null ? null : slot.getId());
        booking.setCapacityHeld(false);
        bookingRepository.save(booking);
    }

    /** A closed booking cannot have an outstanding reschedule holding capacity. */
    private void releasePendingReschedules(Booking booking) {
        rescheduleRequestRepository.findByBookingIdOrderByRequestedAtDesc(booking.getId()).stream()
                .filter(reschedule -> reschedule.getStatus() == RescheduleRequest.RescheduleStatus.PENDING)
                .forEach(reschedule -> {
                    releaseSlot(reschedule);
                    reschedule.setStatus(RescheduleRequest.RescheduleStatus.REJECTED);
                    reschedule.setDecidedAt(LocalDateTime.now());
                    reschedule.setDecisionReason("Booking is no longer active");
                    rescheduleRequestRepository.save(reschedule);
                });
    }

    /** Releases the capacity held on a reschedule's new slot, at most once. */
    private void releaseSlot(RescheduleRequest reschedule) {
        if (!reschedule.isCapacityHeld()) {
            return;
        }
        AvailabilitySlot slot = reschedule.getNewSlot();
        decrementSlot(slot == null ? null : slot.getId());
        reschedule.setCapacityHeld(false);
        rescheduleRequestRepository.save(reschedule);
    }

    private void decrementSlot(Long slotId) {
        if (slotId == null) {
            return;
        }
        AvailabilitySlot slot = slotRepository.findByIdForUpdate(slotId).orElse(null);
        if (slot != null && slot.getBookedCount() > 0) {
            slot.setBookedCount(slot.getBookedCount() - 1);
            slotRepository.save(slot);
        }
    }

    private AppUser currentUser(String username) {
        AppUser user = userRepository.findByPhone(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));
        if (!user.isActive()) {
            throw new ForbiddenException("Account is suspended");
        }
        return user;
    }

    private void requireAccountType(AppUser user, AccountType accountType, String message) {
        if (user.getAccountType() != accountType) {
            throw new ForbiddenException(message);
        }
    }

    private void requireProviderAccount(AppUser user) {
        if (user.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Independent provider account access is required");
        }
    }

    private void audit(AppUser actor, String action, String entityType, Long entityId) {
        AuditLog log = new AuditLog();
        log.setUser(actor);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        auditLogRepository.save(log);
    }

    private void auditBooking(AppUser actor, String action, String entityType,
                              Long entityId, Booking booking) {
        if (booking.getProvider().getInstitution() == null) {
            audit(actor, action, entityType, entityId);
            return;
        }
        AuditLog log = new AuditLog();
        log.setUser(actor);
        log.setInstitution(booking.getProvider().getInstitution());
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails("{\"status\":\"" + booking.getStatus().name() + "\"}");
        auditLogRepository.save(log);
    }
}
