package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.VerificationRecord;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ProviderRegistrationSource;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.VerificationDecision;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ProviderServiceOfferingRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.repository.VerificationRecordRepository;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.ManagedProviderView;
import com.example.conversationHub.web.dto.InstitutionalProviderEditView;
import com.example.conversationHub.web.dto.AdminProviderView;
import com.example.conversationHub.web.dto.AdminIndependentProviderRegistrationRequest;
import com.example.conversationHub.web.dto.IndependentProviderAggregateView;
import com.example.conversationHub.web.dto.ProviderRegistrationResult;
import com.example.conversationHub.web.dto.ProviderDecisionHistoryView;
import com.example.conversationHub.web.dto.ProviderOwnProfileView;
import com.example.conversationHub.web.dto.ProviderStatsView;
import com.example.conversationHub.web.dto.ProviderUpdateRequest;
import com.example.conversationHub.web.dto.RegisterIndependentProviderRequest;
import com.example.conversationHub.web.dto.VerificationDetailView;
import com.example.conversationHub.web.exception.ForbiddenException;
import com.example.conversationHub.domain.Booking;
import com.example.conversationHub.domain.enums.BookingStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@Transactional
public class ProviderManagementService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9+()\\-\\s]{7,30}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final ProviderRepository providerRepository;
    private final ServiceRepository serviceRepository;
    private final AppUserRepository userRepository;
    private final VerificationRecordRepository verificationRecordRepository;
    private final InstitutionRepository institutionRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final BookingRepository bookingRepository;
    private final ProviderServiceOfferingRepository offeringRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final AccountService accountService;
    private final InstitutionAccessService accessService;
    private final InstitutionRoleService roleService;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;

    public ProviderManagementService(ProviderRepository providerRepository,
                                     ServiceRepository serviceRepository,
                                     AppUserRepository userRepository,
                                     VerificationRecordRepository verificationRecordRepository,
                                     InstitutionRepository institutionRepository,
                                     InstitutionMembershipRepository membershipRepository,
                                     BookingRepository bookingRepository,
                                     ProviderServiceOfferingRepository offeringRepository,
                                     AvailabilitySlotRepository slotRepository,
                                     AccountService accountService,
                                     InstitutionAccessService accessService,
                                     InstitutionRoleService roleService,
                                     AuditService auditService,
                                     CurrentUserService currentUserService) {
        this.providerRepository = providerRepository;
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.verificationRecordRepository = verificationRecordRepository;
        this.institutionRepository = institutionRepository;
        this.membershipRepository = membershipRepository;
        this.bookingRepository = bookingRepository;
        this.offeringRepository = offeringRepository;
        this.slotRepository = slotRepository;
        this.accountService = accountService;
        this.accessService = accessService;
        this.roleService = roleService;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
    }

    public Long registerIndependentProvider(RegisterIndependentProviderRequest request) {
        return registerIndependentProvider(request, ProviderRegistrationSource.SELF_SERVICE, null);
    }

    public Long registerIndependentProviderByAdmin(RegisterIndependentProviderRequest request,
                                                   String username) {
        AppUser admin = requireAdmin(username);
        return registerIndependentProvider(request, ProviderRegistrationSource.MAIN_ADMIN, admin);
    }

    /** Main Admin provisions only the account; private professional details are provider-owned. */
    public ProviderRegistrationResult registerIndependentProviderByAdmin(
            AdminIndependentProviderRegistrationRequest request, String username) {
        AppUser admin = requireAdmin(username);
        if (request == null || request.category() == null
                || (request.category() != ServiceCategory.COUNSELLING_COMFORTING
                && request.category() != ServiceCategory.PASTORAL)) {
            throw new IllegalArgumentException("Choose a supported independent-provider category");
        }
        if (request.name() == null || request.name().isBlank() || request.name().length() > 150) {
            throw new IllegalArgumentException("A provider name of at most 150 characters is required");
        }
        if (request.phone() == null || !PHONE_PATTERN.matcher(request.phone().trim()).matches()) {
            throw new IllegalArgumentException("Provider phone number format is invalid");
        }
        if (request.email() != null && !request.email().isBlank()
                && (request.email().length() > 150 || !EMAIL_PATTERN.matcher(request.email().trim()).matches())) {
            throw new IllegalArgumentException("Provider email address format is invalid");
        }
        if (request.languageCode() == null) {
            throw new IllegalArgumentException("Preferred language is required");
        }
        ServiceEntity service = serviceRepository.findByCategoryAndActiveTrue(request.category()).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No active service is configured for this category"));
        String temporaryPassword = generateTemporaryPassword();
        AppUser user = accountService.createUser(request.name().trim(), request.phone().trim(),
                request.email(), temporaryPassword, AccountType.INDEPENDENT_PROVIDER,
                "INDEPENDENT_PROVIDER", request.languageCode(), null, false);
        user.setMustChangePassword(true);

        Provider provider = buildProvider(user, null, service, request.name().trim(), null,
                ServiceMode.IN_PERSON, 24, "Cancel before the appointment cutoff.");
        provider.setRegistrationSource(ProviderRegistrationSource.MAIN_ADMIN);
        provider.setRegisteredBy(admin);
        provider.setIdentityDetails(null);
        provider.setQualifications(null);
        provider.setLocation(null);
        Provider saved = linkAndSave(user, provider);
        recordVerification(saved, null, null, VerificationDecision.PENDING, null);
        auditService.record(admin, "INDEPENDENT_PROVIDER_REGISTERED", "PROVIDER", saved.getId());
        return new ProviderRegistrationResult(request.category(), temporaryPassword);
    }

    @Transactional(readOnly = true)
    public IndependentProviderAggregateView independentProviderAggregates(String username) {
        AppUser admin = requireAdmin(username);
        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (ProviderRepository.CategoryCount row : providerRepository.countIndependentByServiceCategory()) {
            byCategory.put(row.getCategory() == null ? "UNKNOWN" : row.getCategory().name(), row.getCount());
        }
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (VerificationStatus status : VerificationStatus.values()) {
            byStatus.put(status.name(), providerRepository
                    .countByInstitutionIsNullAndVerificationStatus(status));
        }
        return new IndependentProviderAggregateView(
                providerRepository.countByInstitutionIsNull(),
                providerRepository.countByInstitutionIsNullAndRegisteredBy_Id(admin.getId()),
                Map.copyOf(byCategory), Map.copyOf(byStatus));
    }

    private Long registerIndependentProvider(RegisterIndependentProviderRequest request,
                                             ProviderRegistrationSource source,
                                             AppUser registeredBy) {
        ServiceEntity service = requireService(request.serviceId());
        requireIndependentService(service);

        AppUser user = accountService.createUser(
                request.name(),
                request.phone(),
                request.email(),
                request.password(),
                AccountType.INDEPENDENT_PROVIDER,
                "INDEPENDENT_PROVIDER",
                request.languageCode(),
                null,
                false
        );
        user.setMustChangePassword(true);

        Provider provider = buildProvider(
                user,
                null,
                service,
                request.name(),
                request.specialisation(),
                request.serviceMode(),
                request.responseDeadlineHours(),
                request.cancellationRule()
        );
        provider.setRegistrationSource(source);
        provider.setRegisteredBy(registeredBy);
        applyRegistrationDetails(provider, request.location(), request.identityDetails(),
                request.qualifications(), request.minLeadTimeHours(), request.cancellationCutoffHours(),
                request.noShowRule(), request.noShowRestrictionHours());
        Provider saved = linkAndSave(user, provider);
        recordVerification(saved, null, null, VerificationDecision.PENDING, request.documentReference());
        auditService.record(registeredBy == null ? user : registeredBy,
                "INDEPENDENT_PROVIDER_REGISTERED", "PROVIDER", saved.getId());
        return saved.getId();
    }

    public Long createInstitutionalProvider(Long institutionId, String username,
                                            CreateInstitutionalProviderRequest request) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        Institution institution = requireApprovedInstitution(institutionId);
        roleService.ensureDefaultRoles(institution, actor);
        ServiceEntity service = requireService(request.serviceId());
        requireInstitutionalService(service);

        AppUser user = accountService.createUser(
                request.name(),
                request.phone(),
                request.email(),
                request.password(),
                AccountType.INSTITUTIONAL_PROVIDER,
                "INSTITUTIONAL_PROVIDER",
                request.languageCode(),
                institution,
                false
        );
        user.setMustChangePassword(true);

        Provider provider = buildProvider(
                user,
                institution,
                service,
                request.name(),
                request.specialisation(),
                request.serviceMode(),
                request.responseDeadlineHours(),
                request.cancellationRule()
        );
        provider.setRegistrationSource(ProviderRegistrationSource.INSTITUTION);
        provider.setRegisteredBy(actor);
        applyRegistrationDetails(provider, request.location(), request.identityDetails(),
                request.qualifications(), request.minLeadTimeHours(), request.cancellationCutoffHours(),
                request.noShowRule(), request.noShowRestrictionHours());
        Provider saved = linkAndSave(user, provider);
        assignProviderMembership(institution, user, actor);
        recordVerification(saved, institution, null, VerificationDecision.PENDING,
                request.documentReference());
        auditService.record(actor, "INSTITUTIONAL_PROVIDER_CREATED", "PROVIDER", saved.getId());
        return saved.getId();
    }

    @Transactional(readOnly = true)
    public List<AdminProviderView> listPendingIndependentProviders(String username) {
        requireAdmin(username);
        throw new ForbiddenException("Individual provider records are not available to Main Administration");
    }

    @Transactional(readOnly = true)
    public List<AdminProviderView> listIndependentProviders(String username) {
        requireAdmin(username);
        throw new ForbiddenException("Individual provider records are not available to Main Administration");
    }

    @Transactional(readOnly = true)
    public List<ProviderDecisionHistoryView> providerDecisionHistory(Long providerId, String username) {
        requireAdmin(username);
        throw new ForbiddenException("Individual provider verification history is private");
    }

    public void changeIndependentProviderLifecycle(Long providerId, ProviderLifecycleStatus status,
                                                   String reason, String username) {
        requireAdmin(username);
        throw new ForbiddenException("Main Administration cannot manage individual provider accounts");
    }

    /** Main Admin partial deletion: disable a provider without exposing institution operations. */
    public void changeAdminProviderLifecycle(Long providerId, ProviderLifecycleStatus status,
                                              String reason, String username) {
        requireAdmin(username);
        throw new ForbiddenException("Main Administration cannot manage individual provider accounts");
    }

    @Transactional(readOnly = true)
    public List<ManagedProviderView> listInstitutionProviders(Long institutionId, String username) {
        accessService.requireAny(institutionId, username,
                InstitutionAccessService.PROVIDER_LIST_PERMISSIONS.toArray(InstitutionPermission[]::new));
        AppUser actor = accessService.requireUser(username);
        InstitutionMembership membership = accessService.requireMembership(institutionId, username);
        // Provider scope follows the same rule as bookings and schedules: institution-wide
        // authority or explicit assignment (plus the member's own provider profile).
        return providerRepository.findByInstitution_Id(institutionId).stream()
                .filter(provider -> accessService.canAccessProvider(membership, actor, provider))
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public InstitutionalProviderEditView getInstitutionalProviderForEdit(
            Long institutionId, Long providerId, String username) {
        accessService.requireProviderPermission(institutionId, providerId, username,
                InstitutionPermission.PROVIDER_MANAGE);
        Provider provider = requireInstitutionProvider(institutionId, providerId);
        return new InstitutionalProviderEditView(
                provider.getId(),
                pendingOr(provider.getPendingName(), provider.getName()),
                pendingOr(provider.getPendingSpecialisation(), provider.getSpecialisation()),
                provider.getPendingService() == null
                        ? provider.getService().getId() : provider.getPendingService().getId(),
                provider.getPendingServiceMode() == null
                        ? provider.getServiceMode() : provider.getPendingServiceMode(),
                pendingOr(provider.getPendingLocation(), provider.getLocation()),
                provider.getResponseDeadlineHours(), provider.getCancellationRule(),
                provider.getMinLeadTimeHours(), provider.getCancellationCutoffHours(),
                provider.getNoShowRule(), provider.getNoShowRestrictionHours(),
                pendingOr(provider.getPendingIdentityDetails(), provider.getIdentityDetails()),
                pendingOr(provider.getPendingQualifications(), provider.getQualifications()),
                pendingOr(provider.getPendingBiography(), provider.getBiography()),
                pendingOr(provider.getPendingCertifications(), provider.getCertifications()),
                provider.getPendingExperienceYears() == null
                        ? provider.getExperienceYears() : provider.getPendingExperienceYears(),
                pendingOr(provider.getPendingLanguages(), provider.getLanguages()),
                pendingOr(provider.getPendingPublicDescription(), provider.getPublicDescription()),
                provider.getTimezone());
    }

    private String pendingOr(String pending, String current) {
        return pending == null ? current : pending;
    }

    public void verifyIndependentProvider(Long providerId, String username, String reason) {
        decideIndependent(providerId, username, true, "INDEPENDENT_PROVIDER_VERIFIED", reason);
    }

    public void verifyIndependentProvider(Long providerId, String username) {
        verifyIndependentProvider(providerId, username, null);
    }

    public void rejectIndependentProvider(Long providerId, String username, String reason) {
        decideIndependent(providerId, username, false, "INDEPENDENT_PROVIDER_REJECTED", reason);
    }

    public void verifyInstitutionalProvider(Long institutionId, Long providerId, String username) {
        decideInstitutional(institutionId, providerId, username, true,
                "INSTITUTIONAL_PROVIDER_VERIFIED", null);
    }

    public void rejectInstitutionalProvider(Long institutionId, Long providerId, String username,
                                            String reason) {
        decideInstitutional(institutionId, providerId, username, false,
                "INSTITUTIONAL_PROVIDER_REJECTED", reason);
    }

    /** GET /api/providers/me: returns the authenticated provider's own profile. */
    @Transactional(readOnly = true)
    public ProviderOwnProfileView getOwnProviderProfile(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER
                && actor.getAccountType() != AccountType.INSTITUTIONAL_PROVIDER) {
            throw new ForbiddenException("Only provider accounts can view a provider profile");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        String latestReason = verificationRecordRepository.findTopByProviderIdOrderByIdDesc(provider.getId())
                .map(VerificationRecord::getDecisionReason)
                .orElse(null);
        return new ProviderOwnProfileView(
                provider.getId(),
                provider.getName(),
                provider.getSpecialisation(),
                provider.getBiography(),
                provider.getQualifications(),
                provider.getCertifications(),
                provider.getExperienceYears(),
                provider.getLanguages(),
                provider.getPublicDescription(),
                provider.getLocation(),
                provider.getTimezone(),
                provider.getService() == null ? null : provider.getService().getCategory(),
                provider.getService() == null ? null : provider.getService().getServiceType(),
                provider.getServiceMode(),
                provider.getVerificationStatus(),
                provider.getLifecycleStatus(),
                provider.isActive(),
                provider.isPublished(),
                provider.isPendingReverification(),
                latestReason,
                provider.getResponseDeadlineHours(),
                provider.getCancellationRule(),
                provider.getMinLeadTimeHours(),
                provider.getCancellationCutoffHours(),
                provider.getNoShowRule(),
                provider.getNoShowRestrictionHours(),
                provider.getIdentityDetails()
        );
    }

    /** GET /api/providers/me/stats: personal statistics for the authenticated provider only. */
    @Transactional(readOnly = true)
    public ProviderStatsView getOwnProviderStats(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER
                && actor.getAccountType() != AccountType.INSTITUTIONAL_PROVIDER) {
            throw new ForbiddenException("Only provider accounts can view provider statistics");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        List<Booking> bookings = bookingRepository.findByProviderId(provider.getId());
        long pending = bookings.stream().filter(b -> b.getStatus() == BookingStatus.PENDING).count();
        long confirmed = bookings.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED).count();
        long completed = bookings.stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED).count();
        long rejected = bookings.stream().filter(b -> b.getStatus() == BookingStatus.REJECTED).count();
        long cancelled = bookings.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        long noShow = bookings.stream().filter(b -> b.getStatus() == BookingStatus.NO_SHOW).count();
        long expired = bookings.stream().filter(b -> b.getStatus() == BookingStatus.EXPIRED).count();
        long activeOfferings = offeringRepository.countByProviderIdAndActiveTrue(provider.getId());
        LocalDateTime now = LocalDateTime.now();
        long upcomingSlots = slotRepository
                .findByProviderIdAndStartTimeGreaterThanEqualAndEndTimeLessThanEqual(
                        provider.getId(), now, now.plusMonths(3))
                .stream()
                .filter(slot -> !slot.isBlocked() && slot.getBookedCount() < slot.getCapacity())
                .count();
        return new ProviderStatsView(bookings.size(), pending, confirmed, completed, rejected,
                cancelled, noShow, expired, activeOfferings, upcomingSlots);
    }

    /** POST /api/providers/me/resubmit: lets a rejected independent provider resubmit for review. */
    public void resubmitIndependentProvider(String username, ProviderUpdateRequest request) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Only independent providers can resubmit an application");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .filter(p -> p.getInstitution() == null)
                .orElseThrow(() -> new IllegalArgumentException("No independent provider profile for this account"));
        if (provider.getVerificationStatus() != VerificationStatus.REJECTED) {
            throw new IllegalStateException("Only rejected applications can be resubmitted");
        }
        if (request != null) {
            applyDirectResubmissionFields(provider, request);
        }
        provider.setVerificationStatus(VerificationStatus.PENDING);
        provider.setLifecycleStatus(ProviderLifecycleStatus.PENDING);
        provider.setPublished(false);
        provider.setActive(false);
        provider.setPendingReverification(false);
        providerRepository.save(provider);
        recordVerification(provider, null, null, VerificationDecision.PENDING, null, "Resubmitted by provider");
        auditService.record(actor, "INDEPENDENT_PROVIDER_RESUBMITTED", "PROVIDER", provider.getId());
    }

    /** PUT /api/providers/me: changes to verified fields wait for re-verification. */
    public void updateOwnProvider(String username, ProviderUpdateRequest request) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER
                && actor.getAccountType() != AccountType.INSTITUTIONAL_PROVIDER) {
            throw new ForbiddenException("Only provider accounts can update a provider profile");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        validateLocationForMode(provider, request);
        if (actor.getAccountType() == AccountType.INDEPENDENT_PROVIDER
                && provider.getVerificationStatus() != VerificationStatus.VERIFIED) {
            applyDirectResubmissionFields(provider, request);
            providerRepository.save(provider);
        } else {
            applyProfileUpdate(provider, request);
        }
        auditService.record(actor, "PROVIDER_UPDATED", "PROVIDER", provider.getId());
    }

    /** PUT /api/institutions/{id}/providers/{providerId}: manager-scoped profile update. */
    public void updateInstitutionalProvider(Long institutionId, Long providerId, String username,
                                            ProviderUpdateRequest request) {
        AppUser actor = accessService.requireUser(username);
        accessService.requireProviderPermission(institutionId, providerId, username,
                InstitutionPermission.PROVIDER_MANAGE);
        Provider provider = requireInstitutionProvider(institutionId, providerId);
        applyProfileUpdate(provider, request);
        auditService.record(actor, "PROVIDER_UPDATED", "PROVIDER", provider.getId());
    }

    /**
     * FR-4.9: deactivation is soft - bookings and verification history are retained.
     * Allowed for the main administrator, the provider's own account, or its institution manager.
     */
    public void deactivateProvider(Long providerId, String username) {
        AppUser actor = currentUserService.require(username);
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));

        boolean owner = actor.getAccountType() == AccountType.INDEPENDENT_PROVIDER
                && actor.getProvider() != null
                && Objects.equals(actor.getProvider().getId(), provider.getId());
        boolean manager = actor.getAccountType() != AccountType.MAIN_ADMIN
                && provider.getInstitution() != null
                && accessService.hasProviderPermission(provider.getInstitution().getId(), provider,
                        actor, InstitutionPermission.PROVIDER_MANAGE);
        if (!owner && !manager) {
            throw new ForbiddenException("Not authorised to deactivate this provider");
        }

        provider.setActive(false);
        provider.setLifecycleStatus(ProviderLifecycleStatus.INACTIVE);
        providerRepository.save(provider);
        auditService.record(actor, "PROVIDER_DEACTIVATED", "PROVIDER", provider.getId());
    }

    /** NFR-4.8: verification evidence is available to administrators only. */
    @Transactional(readOnly = true)
    public VerificationDetailView verificationDetail(Long providerId, String username) {
        requireAdmin(username);
        throw new ForbiddenException("Private provider profile and verification details are not available to Main Administration");
    }

    private void decideIndependent(Long providerId, String username, boolean approved,
                                   String action, String reason) {
        requireAdmin(username);
        throw new ForbiddenException("No authorized independent-provider verification reviewer is configured");
    }

    private void decideInstitutional(Long institutionId, Long providerId, String username,
                                     boolean approved, String action, String reason) {
        AppUser actor = accessService.requireUser(username);
        reason = normalizeDecisionReason(reason, !approved);
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_VERIFY);
        Institution institution = requireApprovedInstitution(institutionId);
        Provider provider = requireInstitutionProvider(institutionId, providerId);
        applyDecision(provider, approved, institution, actor, action, reason);
    }

    private void applyDecision(Provider provider, boolean approved, Institution institution,
                               AppUser actor, String action, String reason) {
        boolean reverification = provider.isPendingReverification();
        if (approved) {
            applyPendingValues(provider);
            provider.setVerificationStatus(VerificationStatus.VERIFIED);
            provider.setPublished(true);
            if (!reverification) {
                provider.setActive(true);
                provider.setLifecycleStatus(ProviderLifecycleStatus.ACTIVE);
            }
        } else {
            discardPendingValues(provider);
            if (!reverification) {
                provider.setVerificationStatus(VerificationStatus.REJECTED);
                provider.setPublished(false);
                provider.setActive(false);
                provider.setLifecycleStatus(ProviderLifecycleStatus.INACTIVE);
            }
        }
        providerRepository.save(provider);

        if (provider.getUser() != null && !reverification) {
            provider.getUser().setVerified(approved);
            userRepository.save(provider.getUser());
        }

        recordVerification(provider, institution, actor,
                approved ? VerificationDecision.APPROVED : VerificationDecision.REJECTED,
                null, reason);
        auditService.record(actor, action, "PROVIDER", provider.getId());
    }

    private void applyPendingValues(Provider provider) {
        if (!provider.isPendingReverification()) {
            return;
        }
        if (provider.getPendingName() != null) {
            provider.setName(provider.getPendingName());
        }
        if (provider.getPendingSpecialisation() != null) {
            provider.setSpecialisation(provider.getPendingSpecialisation());
        }
        if (provider.getPendingIdentityDetails() != null) {
            provider.setIdentityDetails(provider.getPendingIdentityDetails());
        }
        if (provider.getPendingQualifications() != null) {
            provider.setQualifications(provider.getPendingQualifications());
        }
        if (provider.getPendingLocation() != null) {
            provider.setLocation(provider.getPendingLocation());
        }
        if (provider.getPendingServiceMode() != null) {
            provider.setServiceMode(provider.getPendingServiceMode());
        }
        if (provider.getPendingService() != null) {
            provider.setService(provider.getPendingService());
        }
        if (provider.getPendingBiography() != null) {
            provider.setBiography(provider.getPendingBiography());
        }
        if (provider.getPendingCertifications() != null) {
            provider.setCertifications(provider.getPendingCertifications());
        }
        if (provider.getPendingExperienceYears() != null) {
            provider.setExperienceYears(provider.getPendingExperienceYears());
        }
        if (provider.getPendingLanguages() != null) {
            provider.setLanguages(provider.getPendingLanguages());
        }
        if (provider.getPendingPublicDescription() != null) {
            provider.setPublicDescription(provider.getPendingPublicDescription());
        }
        clearPendingValues(provider);
    }

    private void discardPendingValues(Provider provider) {
        clearPendingValues(provider);
    }

    private void clearPendingValues(Provider provider) {
        provider.setPendingName(null);
        provider.setPendingSpecialisation(null);
        provider.setPendingIdentityDetails(null);
        provider.setPendingQualifications(null);
        provider.setPendingLocation(null);
        provider.setPendingServiceMode(null);
        provider.setPendingService(null);
        provider.setPendingBiography(null);
        provider.setPendingCertifications(null);
        provider.setPendingExperienceYears(null);
        provider.setPendingLanguages(null);
        provider.setPendingPublicDescription(null);
        provider.setPendingReverification(false);
    }

    private void applyDirectResubmissionFields(Provider provider, ProviderUpdateRequest request) {
        if (StringUtils.hasText(request.name())) {
            provider.setName(request.name().trim());
        }
        if (StringUtils.hasText(request.specialisation())) {
            provider.setSpecialisation(request.specialisation().trim());
        }
        if (StringUtils.hasText(request.identityDetails())) {
            provider.setIdentityDetails(request.identityDetails().trim());
        }
        if (StringUtils.hasText(request.qualifications())) {
            provider.setQualifications(request.qualifications().trim());
        }
        if (request.location() != null) {
            provider.setLocation(StringUtils.hasText(request.location()) ? request.location().trim() : null);
        }
        if (request.serviceMode() != null) {
            provider.setServiceMode(request.serviceMode());
        }
        if (request.serviceId() != null) {
            ServiceEntity service = requireService(request.serviceId());
            requireIndependentService(service);
            provider.setService(service);
        }
        if (StringUtils.hasText(request.biography())) {
            provider.setBiography(request.biography().trim());
        }
        if (StringUtils.hasText(request.certifications())) {
            provider.setCertifications(request.certifications().trim());
        }
        if (request.experienceYears() != null) {
            provider.setExperienceYears(request.experienceYears());
        }
        if (StringUtils.hasText(request.languages())) {
            provider.setLanguages(request.languages().trim());
        }
        if (StringUtils.hasText(request.publicDescription())) {
            provider.setPublicDescription(request.publicDescription().trim());
        }
        applyPolicyFields(provider, request);
    }

    private void applyProfileUpdate(Provider provider, ProviderUpdateRequest request) {
        boolean verifiedFieldChanged = false;
        if (StringUtils.hasText(request.name())) {
            provider.setPendingName(request.name());
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.specialisation())) {
            provider.setPendingSpecialisation(request.specialisation());
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.identityDetails())) {
            provider.setPendingIdentityDetails(request.identityDetails());
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.qualifications())) {
            provider.setPendingQualifications(request.qualifications());
            verifiedFieldChanged = true;
        }
        if (request.location() != null) {
            provider.setPendingLocation(StringUtils.hasText(request.location()) ? request.location().trim() : null);
            verifiedFieldChanged = true;
        }
        if (request.serviceMode() != null) {
            provider.setPendingServiceMode(request.serviceMode());
            verifiedFieldChanged = true;
        }
        if (request.serviceId() != null) {
            ServiceEntity service = requireService(request.serviceId());
            if (provider.getInstitution() == null) {
                requireIndependentService(service);
            } else {
                requireInstitutionalService(service);
            }
            provider.setPendingService(service);
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.biography())) {
            provider.setPendingBiography(request.biography().trim());
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.certifications())) {
            provider.setPendingCertifications(request.certifications().trim());
            verifiedFieldChanged = true;
        }
        if (request.experienceYears() != null) {
            provider.setPendingExperienceYears(request.experienceYears());
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.languages())) {
            provider.setPendingLanguages(request.languages().trim());
            verifiedFieldChanged = true;
        }
        if (StringUtils.hasText(request.publicDescription())) {
            provider.setPendingPublicDescription(request.publicDescription().trim());
            verifiedFieldChanged = true;
        }
        if (verifiedFieldChanged) {
            provider.setPendingReverification(true);
        }

        applyPolicyFields(provider, request);
        providerRepository.save(provider);
    }

    private void validateLocationForMode(Provider provider, ProviderUpdateRequest request) {
        ServiceMode mode = request.serviceMode() == null ? provider.getServiceMode() : request.serviceMode();
        String location = request.location() == null ? provider.getLocation() : request.location();
        if (mode != ServiceMode.REMOTE && !StringUtils.hasText(location)) {
            throw new IllegalArgumentException(
                    "Country, region, district / city and physical address are required for in-person services");
        }
    }

    private void applyPolicyFields(Provider provider, ProviderUpdateRequest request) {
        // Policy fields are captured per booking and do not affect the verified snapshot.
        if (StringUtils.hasText(request.timezone())) {
            String tz = request.timezone().trim();
            try {
                ZoneId.of(tz);
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("Invalid timezone identifier: " + tz);
            }
            provider.setTimezone(tz);
        }
        if (request.responseDeadlineHours() != null) {
            provider.setResponseDeadlineHours(request.responseDeadlineHours());
        }
        if (request.cancellationRule() != null) {
            provider.setCancellationRule(request.cancellationRule());
        }
        if (request.minLeadTimeHours() != null) {
            provider.setMinLeadTimeHours(request.minLeadTimeHours());
        }
        if (request.cancellationCutoffHours() != null) {
            provider.setCancellationCutoffHours(request.cancellationCutoffHours());
        }
        if (StringUtils.hasText(request.noShowRule())) {
            provider.setNoShowRule(request.noShowRule());
        }
        if (request.noShowRestrictionHours() != null) {
            provider.setNoShowRestrictionHours(request.noShowRestrictionHours());
        }
    }

    private Provider requireInstitutionProvider(Long institutionId, Long providerId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (provider.getInstitution() == null
                || !Objects.equals(provider.getInstitution().getId(), institutionId)) {
            throw new IllegalArgumentException("Provider does not belong to this institution");
        }
        return provider;
    }

    private ServiceEntity requireService(Long serviceId) {
        ServiceEntity service = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new IllegalArgumentException("Service not found"));
        if (!service.isActive()) {
            throw new IllegalArgumentException("Service is not active");
        }
        return service;
    }

    private void requireIndependentService(ServiceEntity service) {
        if (service.getCategory() != ServiceCategory.COUNSELLING_COMFORTING
                && service.getCategory() != ServiceCategory.PASTORAL) {
            throw new IllegalArgumentException(
                    "Counsellors, comforters, mentors and pastors must be independent providers");
        }
    }

    private void requireInstitutionalService(ServiceEntity service) {
        if (service.getCategory() != ServiceCategory.INSTITUTIONAL
                && service.getCategory() != ServiceCategory.HEALTHCARE) {
            throw new IllegalArgumentException(
                    "Institutional and healthcare providers cannot be independent");
        }
    }

    private Provider buildProvider(AppUser user,
                                   Institution institution,
                                   ServiceEntity service,
                                   String name,
                                   String specialisation,
                                   ServiceMode serviceMode,
                                   Integer responseDeadlineHours,
                                   String cancellationRule) {
        Provider provider = new Provider();
        provider.setUser(user);
        provider.setInstitution(institution);
        provider.setService(service);
        provider.setName(name);
        provider.setSpecialisation(specialisation);
        provider.setServiceMode(serviceMode);
        provider.setVerificationStatus(VerificationStatus.PENDING);
        provider.setResponseDeadlineHours(responseDeadlineHours);
        provider.setCancellationRule(cancellationRule);
        provider.setPublished(false);
        provider.setPendingReverification(false);
        provider.setActive(false);
        provider.setLifecycleStatus(ProviderLifecycleStatus.PENDING);
        return provider;
    }

    private String generateTemporaryPassword() {
        byte[] random = new byte[24];
        SECURE_RANDOM.nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private void applyRegistrationDetails(Provider provider, String location, String identityDetails,
                                          String qualifications, Integer minLeadTimeHours,
                                          Integer cancellationCutoffHours, String noShowRule,
                                          Integer noShowRestrictionHours) {
        provider.setLocation(location);
        provider.setIdentityDetails(identityDetails);
        provider.setQualifications(qualifications);
        provider.setMinLeadTimeHours(minLeadTimeHours == null ? 0 : minLeadTimeHours);
        provider.setCancellationCutoffHours(cancellationCutoffHours == null ? 24 : cancellationCutoffHours);
        if (StringUtils.hasText(noShowRule)) {
            provider.setNoShowRule(noShowRule);
        }
        provider.setNoShowRestrictionHours(noShowRestrictionHours == null ? 24 : noShowRestrictionHours);
    }

    private Provider linkAndSave(AppUser user, Provider provider) {
        Provider saved = providerRepository.save(provider);
        user.setProvider(saved);
        userRepository.save(user);
        return saved;
    }

    private void assignProviderMembership(Institution institution, AppUser user, AppUser actor) {
        InstitutionRole providerRole = roleService.defaultRole(institution.getId(),
                InstitutionRole.SYSTEM_PROVIDER);
        InstitutionMembership membership = membershipRepository
                .findByInstitution_IdAndUser_Id(institution.getId(), user.getId())
                .orElseGet(InstitutionMembership::new);
        membership.setInstitution(institution);
        membership.setUser(user);
        membership.setRole(providerRole);
        membership.setActive(true);
        InstitutionMembership saved = membershipRepository.save(membership);
        auditService.record(actor, "ROLE_ASSIGNED", "INSTITUTION_MEMBERSHIP", saved.getId());
    }

    private void recordVerification(Provider provider, Institution institution,
                                    AppUser decidedBy, VerificationDecision decision) {
        recordVerification(provider, institution, decidedBy, decision, null);
    }

    private void recordVerification(Provider provider, Institution institution,
                                    AppUser decidedBy, VerificationDecision decision,
                                    String documentReference) {
        recordVerification(provider, institution, decidedBy, decision, documentReference, null);
    }

    private void recordVerification(Provider provider, Institution institution,
                                    AppUser decidedBy, VerificationDecision decision,
                                    String documentReference, String decisionReason) {
        VerificationRecord previous = provider.getId() == null ? null
                : verificationRecordRepository.findTopByProviderIdOrderByIdDesc(provider.getId())
                        .orElse(null);
        String reference = StringUtils.hasText(documentReference)
                ? documentReference
                : (previous == null ? null : previous.getDocumentReference());

        VerificationRecord record = new VerificationRecord();
        record.setProvider(provider);
        record.setInstitution(institution);
        record.setIdentityDetails(provider.getIdentityDetails());
        record.setQualifications(provider.getQualifications());
        record.setDocumentReference(reference);
        record.setCredentialReference(reference);
        record.setDecision(decision);
        record.setDecidedBy(decidedBy);
        record.setDecisionReason(decisionReason);
        if (decision != VerificationDecision.PENDING) {
            record.setDecidedAt(LocalDateTime.now());
        }
        verificationRecordRepository.save(record);
    }

    private String normalizeDecisionReason(String reason, boolean required) {
        String normalized = reason == null ? null : reason.trim();
        if (required && (normalized == null || normalized.isEmpty())) {
            throw new IllegalArgumentException("A decision reason is required");
        }
        if (normalized != null && normalized.length() > 1000) {
            throw new IllegalArgumentException("Decision reason must not exceed 1000 characters");
        }
        return normalized == null || normalized.isEmpty() ? null : normalized;
    }

    private AppUser requireAdmin(String username) {
        if (username == null || username.isBlank()) {
            throw new ForbiddenException("Main administrator access is required");
        }
        AppUser user = currentUserService.require(username);
        if (user.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return user;
    }

    private Institution requireApprovedInstitution(Long institutionId) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        if (!institution.getStatus().isOperational()) {
            throw new ForbiddenException("Institution is not approved");
        }
        return institution;
    }

    private ManagedProviderView toView(Provider provider) {
        return new ManagedProviderView(
                provider.getId(),
                provider.getUser() == null ? null : provider.getUser().getId(),
                provider.getName(),
                provider.getService() == null ? null : provider.getService().getCategory(),
                provider.getService() == null ? null : provider.getService().getServiceType(),
                provider.getServiceMode(),
                provider.getVerificationStatus(),
                provider.getResponseDeadlineHours(),
                provider.getCancellationRule(),
                provider.getInstitution() == null ? null : provider.getInstitution().getName(),
                provider.isPublished(),
                provider.isPendingReverification(),
                provider.getLocation(),
                provider.getMinLeadTimeHours(),
                provider.getCancellationCutoffHours(),
                provider.isActive()
        );
    }

    private AdminProviderView toAdminView(Provider provider) {
        return new AdminProviderView(
                provider.getId(),
                provider.getName(),
                provider.getService() == null ? null : provider.getService().getCategory(),
                provider.getService() == null ? null : provider.getService().getServiceType(),
                provider.getRegistrationSource(),
                provider.getLifecycleStatus(),
                provider.getVerificationStatus(),
                provider.isActive(),
                provider.isPublished(),
                provider.isPendingReverification(),
                provider.getRegisteredBy() == null ? null : provider.getRegisteredBy().getId()
        );
    }
}
