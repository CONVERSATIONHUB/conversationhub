package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.ProviderLifecycleStatus;
import com.example.conversationHub.domain.enums.ProviderRegistrationSource;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.domain.enums.VerificationChannel;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ProviderServiceOfferingRepository;
import com.example.conversationHub.repository.ServiceRepository;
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
    private final InstitutionRepository institutionRepository;
    private final BookingRepository bookingRepository;
    private final ProviderServiceOfferingRepository offeringRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final AccountService accountService;
    private final InstitutionAccessService accessService;
    private final InstitutionRoleService roleService;
    private final AuditService auditService;
    private final CurrentUserService currentUserService;
    private final IdentityNotificationService identityNotificationService;

    public ProviderManagementService(ProviderRepository providerRepository,
                                     ServiceRepository serviceRepository,
                                     AppUserRepository userRepository,
                                     InstitutionRepository institutionRepository,
                                     BookingRepository bookingRepository,
                                     ProviderServiceOfferingRepository offeringRepository,
                                     AvailabilitySlotRepository slotRepository,
                                     AccountService accountService,
                                     InstitutionAccessService accessService,
                                     InstitutionRoleService roleService,
                                     AuditService auditService,
                                     CurrentUserService currentUserService,
                                     IdentityNotificationService identityNotificationService) {
        this.providerRepository = providerRepository;
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.institutionRepository = institutionRepository;
        this.bookingRepository = bookingRepository;
        this.offeringRepository = offeringRepository;
        this.slotRepository = slotRepository;
        this.accountService = accountService;
        this.accessService = accessService;
        this.roleService = roleService;
        this.auditService = auditService;
        this.currentUserService = currentUserService;
        this.identityNotificationService = identityNotificationService;
    }

    public Long registerIndependentProvider(RegisterIndependentProviderRequest request) {
        throw new ForbiddenException("Independent Providers are registered by Main Administration");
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
        if (request == null) {
            throw new IllegalArgumentException("Provider registration details are required");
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
        String temporaryPassword = generateTemporaryPassword();
        AppUser user = accountService.createUser(request.name().trim(), request.phone().trim(),
                request.email(), temporaryPassword, AccountType.INDEPENDENT_PROVIDER,
                "INDEPENDENT_PROVIDER", request.languageCode(), null, true);
        user.setMustChangePassword(true);

        Provider provider = buildProvider(user, null, null, request.name().trim(), null,
                ServiceMode.IN_PERSON, 24, "Cancel before the appointment cutoff.");
        provider.setRegistrationSource(ProviderRegistrationSource.MAIN_ADMIN);
        provider.setRegisteredBy(admin);
        provider.setIdentityDetails(null);
        provider.setQualifications(null);
        provider.setLocation(null);
        provider.setActive(true);
        provider.setPublished(true);
        provider.setLifecycleStatus(ProviderLifecycleStatus.ACTIVE);
        // Keep the legacy enum compatible with existing catalogue/query contracts. It no
        // longer represents a qualification decision or a prerequisite for operation.
        provider.setVerificationStatus(VerificationStatus.VERIFIED);
        Provider saved = linkAndSave(user, provider);
        auditService.record(admin, "INDEPENDENT_PROVIDER_REGISTERED", "PROVIDER", saved.getId());
        return new ProviderRegistrationResult(saved.getName(),
                user.getPhone(), temporaryPassword);
    }

    @Transactional(readOnly = true)
    public IndependentProviderAggregateView independentProviderAggregates(String username) {
        AppUser admin = requireAdmin(username);
        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (ProviderRepository.CategoryCount row : providerRepository.countIndependentByServiceCategory()) {
            byCategory.put(row.getCategory() == null ? "UNKNOWN" : row.getCategory().name(), row.getCount());
        }
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (ProviderLifecycleStatus status : ProviderLifecycleStatus.values()) {
            byStatus.put(status.name(), providerRepository
                    .countByInstitutionIsNullAndLifecycleStatus(status));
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

        AppUser user = accountService.createUser(request.name(), request.phone(), request.email(),
                request.password(), AccountType.INDEPENDENT_PROVIDER, "INDEPENDENT_PROVIDER",
                request.languageCode(), null, true);
        user.setMustChangePassword(true);
        Provider provider = buildProvider(user, null, service, request.name(), request.specialisation(),
                request.serviceMode(), request.responseDeadlineHours(), request.cancellationRule());
        provider.setRegistrationSource(source);
        provider.setRegisteredBy(registeredBy);
        applyRegistrationDetails(provider, request.location(), null, null,
                request.minLeadTimeHours(), request.cancellationCutoffHours(),
                request.noShowRule(), request.noShowRestrictionHours());
        provider.setActive(true);
        provider.setPublished(true);
        provider.setLifecycleStatus(ProviderLifecycleStatus.ACTIVE);
        provider.setVerificationStatus(VerificationStatus.VERIFIED);
        Provider saved = linkAndSave(user, provider);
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
        requireInstitutionalService(service, institutionId);

        Provider provider = buildProvider(
                null,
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
        applyRegistrationDetails(provider, request.location(), null,
                null, request.minLeadTimeHours(), request.cancellationCutoffHours(),
                request.noShowRule(), request.noShowRestrictionHours());
        provider.setPublicDescription(StringUtils.hasText(request.publicDescription())
                ? request.publicDescription().trim() : null);
        provider.setExperienceYears(request.experienceYears());
        provider.setActive(true);
        provider.setPublished(true);
        provider.setLifecycleStatus(ProviderLifecycleStatus.ACTIVE);
        provider.setVerificationStatus(VerificationStatus.VERIFIED);
        Provider saved = providerRepository.save(provider);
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
        if (status != ProviderLifecycleStatus.ACTIVE && status != ProviderLifecycleStatus.SUSPENDED) {
            throw new IllegalArgumentException("Provider status must be ACTIVE or SUSPENDED");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (normalizedReason != null && normalizedReason.length() > 1000) {
            throw new IllegalArgumentException("Reason must not exceed 1000 characters");
        }
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (provider.getInstitution() != null) {
            throw new ForbiddenException("Main Administration cannot operate institution-managed providers");
        }
        AppUser admin = currentUserService.require(username);
        provider.setLifecycleStatus(status);
        provider.setActive(status == ProviderLifecycleStatus.ACTIVE);
        provider.setPublished(status == ProviderLifecycleStatus.ACTIVE
                && (provider.getUser() == null || provider.getUser().isVerified()));
        if (provider.getUser() != null) {
            provider.getUser().setActive(status == ProviderLifecycleStatus.ACTIVE);
            userRepository.save(provider.getUser());
        }
        providerRepository.save(provider);
        auditService.record(admin, status == ProviderLifecycleStatus.SUSPENDED
                        ? "INDEPENDENT_PROVIDER_SUSPENDED" : "INDEPENDENT_PROVIDER_REACTIVATED",
                "PROVIDER", provider.getId(), "status=" + status.name());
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
        if (actor.getAccountType() == AccountType.INSTITUTIONAL_PROVIDER) {
            throw new ForbiddenException("Institutional providers cannot browse provider records");
        }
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
        requireAdmin(username);
        throw new ForbiddenException("Qualification verification is not a platform workflow");
    }

    public void verifyIndependentProvider(Long providerId, String username) {
        verifyIndependentProvider(providerId, username, null);
    }

    public void rejectIndependentProvider(Long providerId, String username, String reason) {
        requireAdmin(username);
        throw new ForbiddenException("Qualification verification is not a platform workflow");
    }

    public void verifyInstitutionalProvider(Long institutionId, Long providerId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        throw new ForbiddenException("Qualification verification is not an institution workflow");
    }

    public void rejectInstitutionalProvider(Long institutionId, Long providerId, String username,
                                            String reason) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        throw new ForbiddenException("Qualification verification is not an institution workflow");
    }

    /** GET /api/providers/me: returns the authenticated provider's own profile. */
    @Transactional(readOnly = true)
    public ProviderOwnProfileView getOwnProviderProfile(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Only independent providers can view their provider profile");
        }
        if (!actor.isActive()) {
            throw new ForbiddenException("Provider account is suspended");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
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
                provider.getLifecycleStatus(),
                provider.isActive(),
                provider.isPublished(),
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
        if (!actor.isActive()) {
            throw new ForbiddenException("Provider account is suspended");
        }
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Only independent providers can view provider statistics");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        requireOperationalProvider(provider);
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

    /** Legacy route behavior: keep provider-owned profile editing operational without review. */
    public void resubmitIndependentProvider(String username, ProviderUpdateRequest request) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Only independent providers can update this profile");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .filter(p -> p.getInstitution() == null)
                .orElseThrow(() -> new IllegalArgumentException("No independent provider profile for this account"));
        requireOperationalProvider(provider);
        applyDirectResubmissionFields(provider, request);
        providerRepository.save(provider);
        auditService.record(actor, "PROVIDER_UPDATED", "PROVIDER", provider.getId());
    }

    /** PUT /api/providers/me: provider profile updates take effect immediately. */
    public void updateOwnProvider(String username, ProviderUpdateRequest request) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER) {
            throw new ForbiddenException("Only independent providers can update their provider profile");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        validateLocationForMode(provider, request);
        requireOperationalProvider(provider);
        applyDirectResubmissionFields(provider, request);
        auditService.record(actor, "PROVIDER_UPDATED", "PROVIDER", provider.getId());
    }

    /** PUT /api/institutions/{id}/providers/{providerId}: manager-scoped profile update. */
    public void updateInstitutionalProvider(Long institutionId, Long providerId, String username,
                                            ProviderUpdateRequest request) {
        AppUser actor = accessService.requireUser(username);
        accessService.requireProviderPermission(institutionId, providerId, username,
                InstitutionPermission.PROVIDER_MANAGE);
        Provider provider = requireInstitutionProvider(institutionId, providerId);
        if (request.location() != null && !StringUtils.hasText(request.location())) {
            throw new IllegalArgumentException("Location is required");
        }
        validateLocationForMode(provider, request);
        if (request.serviceId() != null) {
            requireInstitutionalService(requireService(request.serviceId()), institutionId);
        }
        applyDirectResubmissionFields(provider, request);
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
            if (provider.getInstitution() == null) {
                requireIndependentService(service);
            } else {
                requireInstitutionalService(service);
            }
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

    private void requireOperationalProvider(Provider provider) {
        if (!provider.isActive() || provider.getLifecycleStatus() != ProviderLifecycleStatus.ACTIVE) {
            throw new ForbiddenException("Provider account is not active");
        }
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

    private void requireInstitutionalService(ServiceEntity service, Long institutionId) {
        requireInstitutionalService(service);
        if (service.getInstitution() != null
                && !Objects.equals(service.getInstitution().getId(), institutionId)) {
            throw new ForbiddenException("Service belongs to another institution");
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
                provider.getName(),
                provider.getService() == null ? null : provider.getService().getCategory(),
                provider.getService() == null ? null : provider.getService().getServiceType(),
                provider.getServiceMode(),
                provider.getResponseDeadlineHours(),
                provider.getCancellationRule(),
                provider.getInstitution() == null ? null : provider.getInstitution().getName(),
                provider.isPublished(),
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
