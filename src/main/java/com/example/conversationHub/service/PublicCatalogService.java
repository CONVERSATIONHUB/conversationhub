package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ProviderServiceOffering;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionServiceCategoryRepository;
import com.example.conversationHub.repository.ProviderBlockedDateRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ProviderServiceOfferingRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.web.dto.PublicInstitutionView;
import com.example.conversationHub.web.dto.ProviderDetailView;
import com.example.conversationHub.web.dto.ProviderFilter;
import com.example.conversationHub.web.dto.ProviderOfferingView;
import com.example.conversationHub.web.dto.ProviderView;
import com.example.conversationHub.web.dto.SearchProviderView;
import com.example.conversationHub.web.dto.SearchResultsView;
import com.example.conversationHub.web.dto.ServiceRequest;
import com.example.conversationHub.web.dto.ServiceView;
import com.example.conversationHub.web.dto.SlotView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PublicCatalogService {

    private static final long INVALID_ID = -1L;

    private final ServiceRepository serviceRepository;
    private final ProviderRepository providerRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final ProviderBlockedDateRepository blockedDateRepository;
    private final ProviderServiceOfferingRepository offeringRepository;
    private final InstitutionRepository institutionRepository;
    private final InstitutionServiceCategoryRepository institutionServiceCategoryRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public PublicCatalogService(ServiceRepository serviceRepository,
                                ProviderRepository providerRepository,
                                AvailabilitySlotRepository slotRepository,
                                ProviderBlockedDateRepository blockedDateRepository,
                                ProviderServiceOfferingRepository offeringRepository,
                                InstitutionRepository institutionRepository,
                                InstitutionServiceCategoryRepository institutionServiceCategoryRepository,
                                CurrentUserService currentUserService,
                                AuditService auditService) {
        this.serviceRepository = serviceRepository;
        this.providerRepository = providerRepository;
        this.slotRepository = slotRepository;
        this.blockedDateRepository = blockedDateRepository;
        this.offeringRepository = offeringRepository;
        this.institutionRepository = institutionRepository;
        this.institutionServiceCategoryRepository = institutionServiceCategoryRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ServiceView> listServices() {
        return listServices(ProviderFilter.empty());
    }

    @Transactional(readOnly = true)
    public List<ServiceView> listServices(ProviderFilter filter) {
        ProviderFilter f = filter == null ? ProviderFilter.empty() : filter;
        ServiceCategory category = parseCategory(f.category());
        if (StringUtils.hasText(f.category()) && category == null) {
            return List.of();
        }
        Long institutionId = parseId(f.institutionId());
        Long providerId = parseId(f.providerId());
        if (institutionId != null && institutionId == INVALID_ID
                || providerId != null && providerId == INVALID_ID) {
            return List.of();
        }

        boolean providerFiltersPresent = institutionId != null || providerId != null
                || StringUtils.hasText(f.location());
        Set<Long> visibleServiceIds = null;
        if (providerFiltersPresent) {
            visibleServiceIds = publiclyVisibleProviders().stream()
                    .filter(provider -> institutionId == null
                            ? provider.getInstitution() == null
                            : provider.getInstitution() != null
                            && Objects.equals(provider.getInstitution().getId(), institutionId))
                    .filter(provider -> providerId == null
                            || Objects.equals(provider.getId(), providerId))
                    .filter(provider -> !StringUtils.hasText(f.location())
                            || matchesLocation(provider, f.location()))
                    .map(provider -> provider.getService() == null ? null : provider.getService().getId())
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
        }

        final Set<Long> allowedIds = visibleServiceIds;
        return serviceRepository.findByActiveTrue().stream()
                .filter(service -> category == null || service.getCategory() == category)
                .filter(service -> !StringUtils.hasText(f.serviceType())
                        || containsIgnoreCase(service.getServiceType(), f.serviceType()))
                .filter(service -> allowedIds == null || allowedIds.contains(service.getId()))
                .map(this::toServiceView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProviderView> listVerifiedProviders() {
        return listVerifiedProviders(ProviderFilter.empty());
    }

    @Transactional(readOnly = true)
    public List<ProviderView> listVerifiedProviders(ProviderFilter filter) {
        ProviderFilter f = filter == null ? ProviderFilter.empty() : filter;
        ServiceCategory category = parseCategory(f.category());
        if (StringUtils.hasText(f.category()) && category == null) {
            return List.of();
        }
        Long institutionId = parseId(f.institutionId());
        Long providerId = parseId(f.providerId());
        if (institutionId != null && institutionId == INVALID_ID
                || providerId != null && providerId == INVALID_ID) {
            return List.of();
        }

        return publiclyVisibleProviders().stream()
                .filter(provider -> category == null || provider.getService() != null
                        && provider.getService().getCategory() == category)
                .filter(provider -> institutionId == null
                        ? provider.getInstitution() == null
                        : provider.getInstitution() != null
                        && Objects.equals(provider.getInstitution().getId(), institutionId))
                .filter(provider -> providerId == null
                        || Objects.equals(provider.getId(), providerId))
                .filter(provider -> !StringUtils.hasText(f.serviceType())
                        || provider.getService() != null
                        && containsIgnoreCase(provider.getService().getServiceType(), f.serviceType()))
                .filter(provider -> !StringUtils.hasText(f.location())
                        || matchesLocation(provider, f.location()))
                .map(this::toProviderView)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProviderDetailView getProviderDetail(Long providerId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!isPubliclyVisible(provider)) {
            throw new IllegalArgumentException("Provider is not available");
        }
        return toProviderDetailView(provider);
    }

    @Transactional(readOnly = true)
    public ProviderDetailView getProviderDetail(Long providerId, Long selectedInstitutionId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!isPubliclyVisible(provider)) {
            throw new IllegalArgumentException("Provider is not available");
        }
        requireInstitutionSelection(provider, selectedInstitutionId);
        return toProviderDetailView(provider);
    }

    private ProviderDetailView toProviderDetailView(Provider provider) {
        int availableSlots = countAvailableSlots(provider);
        ServiceEntity service = provider.getService();
        List<ProviderOfferingView> offerings = offeringRepository
                .findByProviderIdAndActiveTrueOrderByNameAsc(provider.getId()).stream()
                .map(ProviderOfferingView::from)
                .toList();
        return new ProviderDetailView(
                provider.getId(),
                provider.getName(),
                provider.getInstitution() == null ? null : provider.getInstitution().getName(),
                service == null ? null : service.getServiceType(),
                provider.getSpecialisation(),
                modeLabel(provider.getServiceMode()),
                provider.getLocation(),
                service == null ? null : service.getChargeInformation(),
                provider.getResponseDeadlineHours(),
                provider.getCancellationRule(),
                provider.getMinLeadTimeHours(),
                provider.getCancellationCutoffHours(),
                provider.getNoShowRule(),
                provider.getNoShowRestrictionHours(),
                availableSlots,
                availableSlots > 0,
                provider.getBiography(),
                provider.getCertifications(),
                provider.getExperienceYears(),
                provider.getLanguages(),
                provider.getPublicDescription(),
                provider.getTimezone(),
                offerings
        );
    }

    @Transactional(readOnly = true)
    public List<PublicInstitutionView> listApprovedInstitutions() {
        return listPublicInstitutions(null);
    }

    @Transactional(readOnly = true)
    public List<PublicInstitutionView> listPublicInstitutions(ServiceCategory category) {
        List<Institution> institutions = institutionRepository.findByStatusIn(
                List.of(InstitutionStatus.ACTIVE, InstitutionStatus.APPROVED));
        if (institutions.isEmpty()) {
            return List.of();
        }
        List<Long> ids = institutions.stream().map(Institution::getId).toList();
        var categoriesByInstitution = institutionServiceCategoryRepository.findByInstitution_IdIn(ids).stream()
                .collect(Collectors.groupingBy(
                        row -> row.getInstitution().getId(),
                        Collectors.mapping(com.example.conversationHub.domain.InstitutionServiceCategory::getCategory,
                                Collectors.toList())));
        return institutions.stream()
                .map(institution -> new PublicInstitutionView(institution.getId(), institution.getName(),
                        institution.getType(), institution.getLocation(),
                        List.copyOf(categoriesByInstitution.getOrDefault(institution.getId(), List.of()))))
                .filter(institution -> category == null || institution.serviceCategories().contains(category))
                .sorted(Comparator.comparing(PublicInstitutionView::name, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SlotView> listAvailableSlots(Long providerId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!isPubliclyVisible(provider)) {
            throw new IllegalArgumentException("Provider is not available for bookings");
        }

        return availableSlots(providerId);
    }

    @Transactional(readOnly = true)
    public List<SlotView> listAvailableSlots(Long providerId, Long selectedInstitutionId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!isPubliclyVisible(provider)) {
            throw new IllegalArgumentException("Provider is not available for bookings");
        }
        requireInstitutionSelection(provider, selectedInstitutionId);
        return availableSlots(providerId);
    }

    private List<SlotView> availableSlots(Long providerId) {

        LocalDateTime now = LocalDateTime.now();
        return slotRepository
                .findByProviderIdAndStartTimeGreaterThanEqualAndEndTimeLessThanEqual(
                        providerId, now, now.plusMonths(3))
                .stream()
                .filter(this::isPublicSlotAvailable)
                .map(this::toSlotView)
                .toList();
    }

    /* ---------- Service catalogue administration (NFR-9.3 / BR-15) ---------- */

    @Transactional(readOnly = true)
    public List<ServiceView> listAllServices() {
        return serviceRepository.findAll().stream()
                .map(this::toServiceView)
                .toList();
    }

    public ServiceView createService(ServiceRequest request, String username) {
        requireAdmin(username);
        ServiceCategory category = parseCategory(request.category() == null ? null : request.category().name());
        if (category == null) {
            throw new IllegalArgumentException("Service category is required");
        }
        ServiceEntity entity = new ServiceEntity();
        entity.setCategory(category);
        entity.setServiceType(request.serviceType());
        entity.setDurationMinutes(request.durationMinutes() == null ? 30 : request.durationMinutes());
        entity.setChargeInformation(request.chargeInformation());
        entity.setActive(request.active() == null || request.active());
        ServiceEntity saved = serviceRepository.save(entity);
        auditService.record(currentUserService.require(username), "SERVICE_CREATED", "SERVICE", saved.getId());
        return toServiceView(saved);
    }

    public ServiceView updateService(Long id, ServiceRequest request, String username) {
        AppUser actor = requireAdmin(username);
        Long serviceId = id == null ? request.id() : id;
        if (serviceId == null) {
            throw new IllegalArgumentException("Service id is required");
        }
        ServiceEntity entity = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new IllegalArgumentException("Service not found"));
        if (request.category() != null) {
            entity.setCategory(request.category());
        }
        if (StringUtils.hasText(request.serviceType())) {
            entity.setServiceType(request.serviceType());
        }
        if (request.durationMinutes() != null) {
            entity.setDurationMinutes(request.durationMinutes());
        }
        if (request.chargeInformation() != null) {
            entity.setChargeInformation(request.chargeInformation());
        }
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        ServiceEntity saved = serviceRepository.save(entity);
        auditService.record(actor, "SERVICE_UPDATED", "SERVICE", saved.getId());
        return toServiceView(saved);
    }

    /* ---------- helpers ---------- */

    private List<Provider> publiclyVisibleProviders() {
        return providerRepository
                .findByPublishedTrueAndActiveTrueAndLifecycleStatus(
                        com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE)
                .stream()
                .filter(this::isPubliclyVisible)
                .toList();
    }

    private boolean isPubliclyVisible(Provider provider) {
        return provider.isActive()
                && provider.isPublished()
                && provider.getLifecycleStatus()
                == com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE
                && (provider.getService() == null || provider.getService().isActive())
                && (provider.getInstitution() == null
                || provider.getInstitution().getStatus().isOperational());
    }

    private boolean matchesLocation(Provider provider, String location) {
        if (containsIgnoreCase(provider.getLocation(), location)) {
            return true;
        }
        return provider.getInstitution() != null
                && containsIgnoreCase(provider.getInstitution().getLocation(), location);
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
    }

    private ServiceCategory parseCategory(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return ServiceCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Long parseId(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            return INVALID_ID;
        }
    }

    private String modeLabel(ServiceMode mode) {
        return mode == null ? null : mode.getLabel();
    }

    private int countAvailableSlots(Provider provider) {
        LocalDateTime now = LocalDateTime.now();
        return (int) slotRepository
                .findByProviderIdAndStartTimeGreaterThanEqualAndEndTimeLessThanEqual(
                        provider.getId(), now, now.plusMonths(3))
                .stream()
                .filter(this::isPublicSlotAvailable)
                .count();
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

    private SlotView toSlotView(AvailabilitySlot slot) {
        return new SlotView(
                slot.getId(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getCapacity(),
                slot.getCapacity() - slot.getBookedCount()
        );
    }

    private ServiceView toServiceView(ServiceEntity entity) {
        return new ServiceView(
                entity.getId(),
                entity.getCategory(),
                entity.getServiceType(),
                entity.getDurationMinutes(),
                entity.getChargeInformation(),
                entity.isActive()
        );
    }

    @Transactional(readOnly = true)
    public List<ProviderView> listVerifiedProviders(ProviderFilter filter, String pricing) {
        return listVerifiedProviders(filter).stream()
                .filter(view -> {
                    if (!StringUtils.hasText(pricing)) {
                        return true;
                    }
                    return providerRepository.findById(view.id())
                            .map(provider -> matchesPricing(provider, pricing))
                            .orElse(false);
                })
                .toList();
    }

    private ProviderView toProviderView(Provider provider) {
        int availableSlots = countAvailableSlots(provider);
        List<ProviderServiceOffering> activeOfferings = offeringRepository
                .findByProviderIdAndActiveTrueOrderByNameAsc(provider.getId());
        boolean hasFree = hasFreePricing(provider, activeOfferings);
        ProviderServiceOffering cheapestPaid = activeOfferings.stream()
                .filter(o -> !o.isFreeService() && o.getPrice() != null)
                .min(Comparator.comparing(ProviderServiceOffering::getPrice))
                .orElse(null);
        return new ProviderView(
                provider.getId(),
                provider.getName(),
                provider.getSpecialisation(),
                provider.getServiceMode(),
                provider.getResponseDeadlineHours(),
                provider.getCancellationRule(),
                provider.getService() == null ? null : provider.getService().getServiceType(),
                provider.getInstitution() == null ? null : provider.getInstitution().getName(),
                provider.getLocation(),
                provider.getService() == null ? null : provider.getService().getChargeInformation(),
                modeLabel(provider.getServiceMode()),
                availableSlots,
                availableSlots > 0,
                hasFree,
                cheapestPaid == null ? null : cheapestPaid.getPrice(),
                cheapestPaid == null ? null : cheapestPaid.getCurrency()
        );
    }

    private boolean hasFreePricing(Provider provider, List<ProviderServiceOffering> offerings) {
        if (!offerings.isEmpty()) {
            return offerings.stream().anyMatch(ProviderServiceOffering::isFreeService);
        }
        if (provider.getService() != null && provider.getService().getCategory() == ServiceCategory.PASTORAL) {
            return true;
        }
        String charge = provider.getService() == null ? null : provider.getService().getChargeInformation();
        return charge != null && charge.toLowerCase(Locale.ROOT).contains("free");
    }

    private boolean matchesPricing(Provider provider, String pricing) {
        if (!StringUtils.hasText(pricing)) {
            return true;
        }
        List<ProviderServiceOffering> offerings = offeringRepository
                .findByProviderIdAndActiveTrueOrderByNameAsc(provider.getId());
        boolean hasFree = hasFreePricing(provider, offerings);
        boolean hasPaid = offerings.stream().anyMatch(o -> !o.isFreeService())
                || (offerings.isEmpty() && provider.getService() != null
                && StringUtils.hasText(provider.getService().getChargeInformation())
                && !provider.getService().getChargeInformation().toLowerCase(Locale.ROOT).contains("free"));
        if ("free".equalsIgnoreCase(pricing)) {
            return hasFree;
        }
        if ("paid".equalsIgnoreCase(pricing)) {
            return hasPaid;
        }
        return true;
    }

    @Transactional(readOnly = true)
    public PublicInstitutionView findPublicInstitution(Long institutionId) {
        return institutionRepository.findById(institutionId)
                .filter(i -> i.getStatus().isOperational())
                .map(i -> new PublicInstitutionView(i.getId(), i.getName(), i.getType(), i.getLocation(),
                        institutionServiceCategoryRepository.findByInstitution_Id(i.getId()).stream()
                                .map(com.example.conversationHub.domain.InstitutionServiceCategory::getCategory)
                                .toList()))
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<ProviderView> listVerifiedProvidersForInstitution(Long institutionId) {
        return publiclyVisibleProviders().stream()
                .filter(p -> p.getInstitution() != null && Objects.equals(p.getInstitution().getId(), institutionId))
                .map(this::toProviderView)
                .toList();
    }

    @Transactional(readOnly = true)
    public SearchResultsView search(String q,
                                    ServiceCategory category,
                                    Long institutionId,
                                    String location,
                                    String specialization,
                                    java.time.LocalDate date,
                                    java.time.LocalTime timeFrom,
                                    java.time.LocalTime timeTo,
                                    String availability,
                                    String sort) {
        return search(q, category, institutionId, location, specialization,
                date, timeFrom, timeTo, availability, null, sort);
    }

    @Transactional(readOnly = true)
    public SearchResultsView search(String q,
                                    ServiceCategory category,
                                    Long institutionId,
                                    String location,
                                    String specialization,
                                    java.time.LocalDate date,
                                    java.time.LocalTime timeFrom,
                                    java.time.LocalTime timeTo,
                                    String availability,
                                    String pricing,
                                    String sort) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String loc = location == null ? "" : location.trim().toLowerCase(Locale.ROOT);
        String spec = specialization == null ? "" : specialization.trim().toLowerCase(Locale.ROOT);
        boolean wantAvailable = "available".equals(availability);
        boolean wantUnavailable = "unavailable".equals(availability);

        List<Provider> visibleProviders = publiclyVisibleProviders();
        List<PublicInstitutionView> approvedInstitutions = listPublicInstitutions(null);

        List<SearchProviderView> providerResults = visibleProviders.stream()
                .filter(p -> category == null || (p.getService() != null && p.getService().getCategory() == category))
                .filter(p -> institutionId == null
                        ? p.getInstitution() == null
                        : p.getInstitution() != null && Objects.equals(p.getInstitution().getId(), institutionId))
                .filter(p -> loc.isEmpty() || matchesLocation(p, loc))
                .filter(p -> spec.isEmpty() || containsIgnoreCase(p.getSpecialisation(), spec)
                        || (p.getService() != null && containsIgnoreCase(p.getService().getServiceType(), spec)))
                .filter(p -> query.isEmpty() || containsIgnoreCase(p.getName(), query)
                        || containsIgnoreCase(p.getSpecialisation(), query)
                        || (p.getService() != null && containsIgnoreCase(p.getService().getServiceType(), query))
                        || (p.getInstitution() != null && containsIgnoreCase(p.getInstitution().getName(), query)))
                .filter(p -> matchesPricing(p, pricing))
                .filter(p -> matchesAvailability(p, date, timeFrom, timeTo, wantAvailable, wantUnavailable))
                .map(p -> {
                    int availableSlots = countAvailableSlots(p, date, timeFrom, timeTo);
                    return new SearchProviderView(
                            p.getId(),
                            p.getName(),
                            p.getSpecialisation(),
                            p.getService() == null ? null : p.getService().getServiceType(),
                            p.getInstitution() == null ? null : p.getInstitution().getName(),
                            p.getLocation(),
                            p.getService() == null ? null : p.getService().getId(),
                            p.getInstitution() == null ? null : p.getInstitution().getId(),
                            availableSlots > 0
                    );
                })
                .sorted(searchProviderComparator(sort))
                .toList();

        List<ServiceView> serviceResults = serviceRepository.findByActiveTrue().stream()
                .filter(s -> category == null || s.getCategory() == category)
                .filter(s -> query.isEmpty() || containsIgnoreCase(s.getServiceType(), query)
                        || (s.getCategory() != null && containsIgnoreCase(s.getCategory().name(), query)))
                .filter(s -> providerResults.stream().anyMatch(p -> Objects.equals(p.serviceId(), s.getId())))
                .map(this::toServiceView)
                .toList();

        List<PublicInstitutionView> institutionResults = approvedInstitutions.stream()
                .filter(i -> institutionId == null || Objects.equals(i.id(), institutionId))
                .filter(i -> loc.isEmpty() || containsIgnoreCase(i.location(), loc))
                .filter(i -> query.isEmpty() || containsIgnoreCase(i.name(), query)
                        || containsIgnoreCase(i.location(), query)
                        || (i.type() != null && containsIgnoreCase(i.type().name(), query)))
                .filter(i -> category == null || i.serviceCategories().contains(category))
                .sorted(java.util.Comparator.comparing(PublicInstitutionView::name, java.util.Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        List<PublicInstitutionView> institutionOptions = approvedInstitutions.stream()
                .sorted(java.util.Comparator.comparing(PublicInstitutionView::name, java.util.Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        int total = serviceResults.size() + providerResults.size() + institutionResults.size();
        return new SearchResultsView(serviceResults, providerResults, institutionResults, institutionOptions, total);
    }

    private void requireInstitutionSelection(Provider provider, Long selectedInstitutionId) {
        if (provider.getInstitution() != null
                && !Objects.equals(provider.getInstitution().getId(), selectedInstitutionId)) {
            throw new IllegalArgumentException("Select this institution before viewing its providers");
        }
    }

    private boolean matchesAvailability(Provider provider,
                                        java.time.LocalDate date,
                                        java.time.LocalTime timeFrom,
                                        java.time.LocalTime timeTo,
                                        boolean wantAvailable,
                                        boolean wantUnavailable) {
        boolean hasSlot = countAvailableSlots(provider, date, timeFrom, timeTo) > 0;
        if (wantAvailable) return hasSlot;
        if (wantUnavailable) return !hasSlot;
        if (date != null || timeFrom != null || timeTo != null) return hasSlot;
        return true;
    }

    private int countAvailableSlots(Provider provider, java.time.LocalDate date,
                                    java.time.LocalTime timeFrom, java.time.LocalTime timeTo) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime rangeStart = date == null ? now : date.atStartOfDay();
        if (rangeStart.isBefore(now)) rangeStart = now;
        LocalDateTime rangeEnd = date == null ? now.plusMonths(3) : date.atTime(23, 59, 59);
        return (int) slotRepository
                .findByProviderIdAndStartTimeGreaterThanEqualAndEndTimeLessThanEqual(provider.getId(), rangeStart, rangeEnd)
                .stream()
                .filter(this::isPublicSlotAvailable)
                .filter(slot -> timeFrom == null || !slot.getStartTime().toLocalTime().isBefore(timeFrom))
                .filter(slot -> timeTo == null || slot.getStartTime().toLocalTime().isBefore(timeTo))
                .count();
    }

    private boolean isPublicSlotAvailable(AvailabilitySlot slot) {
        if (slot.isBlocked() || slot.getBookedCount() >= slot.getCapacity()) return false;
        if (slot.getRecurrence() != null && !slot.getRecurrence().isActive()) return false;
        return blockedDateRepository
                .findByProviderIdAndBlockedDateBetweenOrderByBlockedDateAscStartTimeAsc(
                        slot.getProvider().getId(), slot.getStartTime().toLocalDate(), slot.getEndTime().toLocalDate())
                .stream()
                .noneMatch(blocked -> {
                    LocalDateTime blockedStart = blocked.getBlockedDate().atTime(blocked.getStartTime());
                    LocalDateTime blockedEnd = blocked.getBlockedDate().atTime(blocked.getEndTime());
                    return blockedStart.isBefore(slot.getEndTime()) && blockedEnd.isAfter(slot.getStartTime());
                });
    }

    private java.util.Comparator<SearchProviderView> searchProviderComparator(String sort) {
        if ("name".equals(sort)) {
            return java.util.Comparator.comparing(SearchProviderView::name, java.util.Comparator.nullsLast(String::compareToIgnoreCase));
        }
        if ("availability".equals(sort)) {
            return java.util.Comparator.comparing(SearchProviderView::available).reversed()
                    .thenComparing(SearchProviderView::name, java.util.Comparator.nullsLast(String::compareToIgnoreCase));
        }
        return java.util.Comparator.comparing(SearchProviderView::name, java.util.Comparator.nullsLast(String::compareToIgnoreCase));
    }
}
