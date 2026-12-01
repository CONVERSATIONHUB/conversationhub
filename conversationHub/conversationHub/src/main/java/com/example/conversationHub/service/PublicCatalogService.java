package com.example.conversationHub.service;

import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.VerificationStatus;
import com.example.conversationHub.repository.AvailabilitySlotRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.web.dto.InstitutionView;
import com.example.conversationHub.web.dto.ProviderView;
import com.example.conversationHub.web.dto.ServiceView;
import com.example.conversationHub.web.dto.SlotView;
import com.example.conversationHub.web.dto.SearchProviderView;
import com.example.conversationHub.web.dto.SearchResultsView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PublicCatalogService {

    private final ServiceRepository serviceRepository;
    private final ProviderRepository providerRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final InstitutionRepository institutionRepository;

    public PublicCatalogService(ServiceRepository serviceRepository,
                                ProviderRepository providerRepository,
                                AvailabilitySlotRepository slotRepository,
                                InstitutionRepository institutionRepository) {
        this.serviceRepository = serviceRepository;
        this.providerRepository = providerRepository;
        this.slotRepository = slotRepository;
        this.institutionRepository = institutionRepository;
    }

    @Transactional(readOnly = true)
    public List<ServiceView> listServices() {
        return serviceRepository.findAll().stream()
                .filter(ServiceEntity::isActive)
                .map(this::toServiceView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProviderView> listVerifiedProviders() {
        return providerRepository.findByVerificationStatus(VerificationStatus.VERIFIED).stream()
                .filter(Provider::isActive)
                .map(this::toProviderView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InstitutionView> listApprovedInstitutions() {
        return institutionRepository.findByStatus(InstitutionStatus.APPROVED).stream()
                .map(this::toInstitutionView)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProviderView findVerifiedProvider(Long id) {
        return providerRepository.findById(id)
                .filter(Provider::isActive)
                .filter(provider -> provider.getVerificationStatus() == VerificationStatus.VERIFIED)
                .filter(provider -> provider.getInstitution() == null
                        || provider.getInstitution().getStatus() == InstitutionStatus.APPROVED)
                .map(this::toProviderView).orElse(null);
    }

    @Transactional(readOnly = true)
    public InstitutionView findApprovedInstitution(Long id) {
        return institutionRepository.findById(id)
                .filter(institution -> institution.getStatus() == InstitutionStatus.APPROVED)
                .map(this::toInstitutionView).orElse(null);
    }

    @Transactional(readOnly = true)
    public InstitutionView findPublicInstitution(Long id) {
        return findApprovedInstitution(id);
    }

    @Transactional(readOnly = true)
    public List<ProviderView> listVerifiedProvidersForInstitution(Long institutionId) {
        return providerRepository.findByInstitution_IdAndVerificationStatus(institutionId, VerificationStatus.VERIFIED)
                .stream().filter(Provider::isActive).map(this::toProviderView).toList();
    }

    @Transactional(readOnly = true)
    public SearchResultsView search(String query, ServiceCategory category, Long institutionId,
                                    String location, String specialisation, LocalDate date,
                                    LocalTime timeFrom, LocalTime timeTo,
                                    String availability, String sort) {
        String term = query == null ? "" : query.trim();
        String place = location == null ? "" : location.trim();
        String specialty = specialisation == null ? "" : specialisation.trim();
        List<Provider> eligibleProviders = providerRepository.findByVerificationStatus(VerificationStatus.VERIFIED)
                .stream().filter(Provider::isActive)
                .filter(provider -> provider.getInstitution() == null
                        || provider.getInstitution().getStatus() == InstitutionStatus.APPROVED)
                .toList();

        Map<Long, LocalDateTime> nextAvailability = new HashMap<>();
        if (!eligibleProviders.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime from = date == null ? now : date.atStartOfDay().isBefore(now) ? now : date.atStartOfDay();
            LocalDateTime until = date == null ? now.plusMonths(3) : date.plusDays(1).atStartOfDay();
            if (!until.isBefore(from) && !dateOutsideSearchWindow(date, now)) {
                List<Long> providerIds = eligibleProviders.stream().map(Provider::getId).toList();
                slotRepository.findByProviderIdInAndStartTimeGreaterThanEqualAndStartTimeLessThanAndBlockedFalse(
                                providerIds, from, until)
                        .stream()
                        .filter(slot -> slot.getBookedCount() < slot.getCapacity())
                        .filter(slot -> timeFrom == null || !slot.getStartTime().toLocalTime().isBefore(timeFrom))
                        .filter(slot -> timeTo == null || !slot.getStartTime().toLocalTime().isAfter(timeTo))
                        .forEach(slot -> nextAvailability.merge(slot.getProvider().getId(), slot.getStartTime(),
                                (oldValue, newValue) -> oldValue.isBefore(newValue) ? oldValue : newValue));
            }
        }

        final String searchLocation = place;
        final String searchSpecialisation = specialty;
        List<SearchProviderView> allSearchProviders = eligibleProviders.stream()
                .map(provider -> new SearchProviderView(
                        provider.getId(),
                        provider.getService() == null ? null : provider.getService().getId(),
                        provider.getInstitution() == null ? null : provider.getInstitution().getId(),
                        provider.getName(), provider.getSpecialisation(),
                        provider.getService() == null ? null : provider.getService().getServiceType(),
                        provider.getService() == null ? null : provider.getService().getCategory(),
                        provider.getInstitution() == null ? null : provider.getInstitution().getName(),
                        provider.getInstitution() == null ? null : provider.getInstitution().getLocation(),
                        nextAvailability.containsKey(provider.getId()), nextAvailability.get(provider.getId())))
                .toList();

        List<SearchProviderView> providers = allSearchProviders.stream()
                .filter(provider -> category == null || provider.category() == category)
                .filter(provider -> institutionId == null || institutionId.equals(provider.institutionId()))
                .filter(provider -> contains(provider.location(), searchLocation))
                .filter(provider -> contains(provider.specialisation(), searchSpecialisation))
                .filter(provider -> matches(term, provider.name(), provider.specialisation(), provider.serviceType(),
                        categoryLabel(provider.category()), provider.institutionName(), provider.location()))
                .filter(provider -> availability == null || availability.isBlank()
                        || ("available".equals(availability) == provider.available()))
                .toList();

        boolean providerConstraint = institutionId != null || !searchLocation.isBlank()
                || !searchSpecialisation.isBlank() || date != null || timeFrom != null || timeTo != null
                || availability != null && !availability.isBlank();
        Set<Long> matchedServiceIds = providers.stream().map(SearchProviderView::serviceId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Set<Long> matchedInstitutionIds = providers.stream().map(SearchProviderView::institutionId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());

        List<ServiceView> services = listServices().stream()
                .filter(service -> category == null || service.category() == category)
                .filter(service -> matches(term, service.serviceType(), categoryLabel(service.category()), service.chargeInformation())
                        || matchedServiceIds.contains(service.id()))
                .filter(service -> !providerConstraint || matchedServiceIds.contains(service.id()))
                .toList();

        List<InstitutionView> institutionOptions = listApprovedInstitutions();
        List<InstitutionView> institutions = institutionOptions.stream()
                .filter(institution -> institutionId == null || institutionId.equals(institution.id()))
                .filter(institution -> contains(institution.location(), searchLocation))
                .filter(institution -> matches(term, institution.name(), institution.type().name(), institution.location())
                        || matchedInstitutionIds.contains(institution.id()))
                .filter(institution -> category == null && !providerConstraint
                        || matchedInstitutionIds.contains(institution.id()))
                .toList();

        Comparator<SearchProviderView> providerOrder;
        Comparator<ServiceView> serviceOrder;
        Comparator<InstitutionView> institutionOrder;
        if ("name".equals(sort)) {
            providerOrder = Comparator.comparing(SearchProviderView::name, String.CASE_INSENSITIVE_ORDER);
            serviceOrder = Comparator.comparing(ServiceView::serviceType, String.CASE_INSENSITIVE_ORDER);
            institutionOrder = Comparator.comparing(InstitutionView::name, String.CASE_INSENSITIVE_ORDER);
        } else if ("availability".equals(sort)) {
            providerOrder = Comparator.comparing(SearchProviderView::nextAvailable,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            Map<Long, LocalDateTime> serviceAvailability = new HashMap<>();
            Map<Long, LocalDateTime> institutionAvailability = new HashMap<>();
            providers.stream().filter(SearchProviderView::available).forEach(provider -> {
                serviceAvailability.merge(provider.serviceId(), provider.nextAvailable(), PublicCatalogService::earlier);
                if (provider.institutionId() != null) {
                    institutionAvailability.merge(provider.institutionId(), provider.nextAvailable(), PublicCatalogService::earlier);
                }
            });
            serviceOrder = Comparator.comparing((ServiceView service) -> serviceAvailability.get(service.id()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            institutionOrder = Comparator.comparing((InstitutionView institution) -> institutionAvailability.get(institution.id()),
                    Comparator.nullsLast(Comparator.naturalOrder()));
        } else {
            providerOrder = Comparator.comparingInt((SearchProviderView provider) -> relevance(term, provider.name(),
                    provider.specialisation(), provider.serviceType(), provider.institutionName())).reversed();
            serviceOrder = Comparator.comparingInt((ServiceView service) -> relevance(term, service.serviceType(),
                    categoryLabel(service.category()), service.chargeInformation())).reversed();
            institutionOrder = Comparator.comparingInt((InstitutionView institution) -> relevance(term,
                    institution.name(), institution.location(), institution.type().name())).reversed();
        }
        providers = providers.stream().sorted(providerOrder).toList();
        services = services.stream().sorted(serviceOrder).toList();
        institutions = institutions.stream().sorted(institutionOrder).toList();

        return new SearchResultsView(services, providers, institutions, institutionOptions,
                services.size() + providers.size() + institutions.size());
    }

    private static boolean dateOutsideSearchWindow(LocalDate date, LocalDateTime now) {
        return date != null && (date.isBefore(now.toLocalDate()) || date.isAfter(now.plusMonths(3).toLocalDate()));
    }

    private static LocalDateTime earlier(LocalDateTime first, LocalDateTime second) {
        if (first == null) return second;
        if (second == null) return first;
        return first.isBefore(second) ? first : second;
    }

    private static String categoryLabel(ServiceCategory category) {
        if (category == null) return "";
        return switch (category) {
            case INSTITUTIONAL -> "Institutional Appointments";
            case HEALTHCARE -> "Healthcare Appointments";
            case COUNSELLING_COMFORTING -> "Counselling & Comforting";
            case PASTORAL -> "Pastoral Support";
        };
    }

    private static boolean contains(String value, String term) {
        return term == null || term.isBlank() || value != null
                && value.toLowerCase(java.util.Locale.ROOT).contains(term.toLowerCase(java.util.Locale.ROOT));
    }

    private static boolean matches(String query, String... fields) {
        if (query == null || query.isBlank()) return true;
        String content = String.join(" ", java.util.Arrays.stream(fields).filter(java.util.Objects::nonNull).toList())
                .toLowerCase(java.util.Locale.ROOT);
        return java.util.Arrays.stream(query.toLowerCase(java.util.Locale.ROOT).trim().split("\\s+"))
                .allMatch(content::contains);
    }

    private static int relevance(String query, String primary, String... secondary) {
        if (query == null || query.isBlank()) return 0;
        int score = 0;
        for (String word : query.toLowerCase(java.util.Locale.ROOT).trim().split("\\s+")) {
            if (primary != null && primary.toLowerCase(java.util.Locale.ROOT).contains(word)) score += 4;
            else if (java.util.Arrays.stream(secondary).anyMatch(value -> contains(value, word))) score += 2;
        }
        return score;
    }

    @Transactional(readOnly = true)
    public List<SlotView> listAvailableSlots(Long providerId) {
        Provider provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found"));
        if (!provider.isActive() || provider.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new IllegalArgumentException("Provider is not available for bookings");
        }
        if (provider.getInstitution() != null
                && provider.getInstitution().getStatus() != InstitutionStatus.APPROVED) {
            throw new IllegalArgumentException("Provider institution is not approved");
        }

        LocalDateTime now = LocalDateTime.now();
        return slotRepository
                .findByProviderIdAndStartTimeGreaterThanEqualAndEndTimeLessThanEqual(
                        providerId, now, now.plusMonths(3))
                .stream()
                .filter(slot -> !slot.isBlocked())
                .filter(slot -> slot.getBookedCount() < slot.getCapacity())
                .map(this::toSlotView)
                .toList();
    }

    private InstitutionView toInstitutionView(Institution institution) {
        return new InstitutionView(
                institution.getId(),
                institution.getName(),
                institution.getType(),
                institution.getLocation(),
                institution.getStatus(),
                institution.getManager() == null ? null : institution.getManager().getName()
        );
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
                entity.getChargeInformation()
        );
    }

    private ProviderView toProviderView(Provider provider) {
        return new ProviderView(
                provider.getId(),
                provider.getName(),
                provider.getSpecialisation(),
                provider.getServiceMode(),
                provider.getVerificationStatus(),
                provider.getResponseDeadlineHours(),
                provider.getCancellationRule(),
                provider.getService() == null ? null : provider.getService().getServiceType()
        );
    }
}
