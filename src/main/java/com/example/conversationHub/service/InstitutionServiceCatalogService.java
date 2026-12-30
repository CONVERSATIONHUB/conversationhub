package com.example.conversationHub.service;

import com.example.conversationHub.domain.InstitutionServiceCategory;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.InstitutionServiceCategoryRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.web.dto.ServiceRequest;
import com.example.conversationHub.web.dto.ServiceView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional
public class InstitutionServiceCatalogService {

    private final ServiceRepository serviceRepository;
    private final InstitutionRepository institutionRepository;
    private final InstitutionServiceCategoryRepository categoryRepository;
    private final InstitutionAccessService accessService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public InstitutionServiceCatalogService(ServiceRepository serviceRepository,
                                            InstitutionRepository institutionRepository,
                                            InstitutionServiceCategoryRepository categoryRepository,
                                            InstitutionAccessService accessService,
                                            CurrentUserService currentUserService,
                                            AuditService auditService) {
        this.serviceRepository = serviceRepository;
        this.institutionRepository = institutionRepository;
        this.categoryRepository = categoryRepository;
        this.accessService = accessService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ServiceView> list(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        return serviceRepository.findByInstitution_Id(institutionId).stream()
                .sorted(Comparator.comparing(ServiceEntity::getServiceType, String.CASE_INSENSITIVE_ORDER))
                .map(this::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ServiceView> listAssignable(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        List<ServiceEntity> result = new ArrayList<>(serviceRepository.findByInstitution_IdAndActiveTrue(institutionId));
        serviceRepository.findByActiveTrue().stream()
                .filter(service -> service.getInstitution() == null)
                .filter(service -> isInstitutionCategory(service.getCategory()))
                .forEach(result::add);
        return result.stream().distinct()
                .sorted(Comparator.comparing(ServiceEntity::getServiceType, String.CASE_INSENSITIVE_ORDER))
                .map(this::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ServiceCategory> categories(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        List<ServiceCategory> allowed = categoryRepository.findByInstitution_Id(institutionId).stream()
                .map(InstitutionServiceCategory::getCategory)
                .filter(InstitutionServiceCatalogService::isInstitutionCategory)
                .distinct()
                .sorted()
                .toList();
        return allowed;
    }

    public ServiceView create(Long institutionId, String username, ServiceRequest request) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        validateFields(institutionId, null, request);
        ServiceEntity service = new ServiceEntity();
        service.setInstitution(institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found")));
        applyFields(service, request);
        service.setActive(true);
        ServiceEntity saved = serviceRepository.save(service);
        auditService.record(currentUserService.require(username), "INSTITUTION_SERVICE_CREATED",
                "SERVICE", saved.getId());
        return view(saved);
    }

    public ServiceView update(Long institutionId, Long serviceId, String username, ServiceRequest request) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        ServiceEntity service = serviceRepository.findByIdAndInstitution_Id(serviceId, institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution service not found"));
        validateFields(institutionId, serviceId, request);
        applyFields(service, request);
        ServiceEntity saved = serviceRepository.save(service);
        auditService.record(currentUserService.require(username), "INSTITUTION_SERVICE_UPDATED",
                "SERVICE", saved.getId());
        return view(saved);
    }

    public ServiceView setActive(Long institutionId, Long serviceId, String username, boolean active) {
        accessService.require(institutionId, username, InstitutionPermission.PROVIDER_MANAGE);
        ServiceEntity service = serviceRepository.findByIdAndInstitution_Id(serviceId, institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution service not found"));
        service.setActive(active);
        ServiceEntity saved = serviceRepository.save(service);
        auditService.record(currentUserService.require(username), active
                        ? "INSTITUTION_SERVICE_ACTIVATED" : "INSTITUTION_SERVICE_DEACTIVATED",
                "SERVICE", saved.getId());
        return view(saved);
    }

    private void validateFields(Long institutionId, Long serviceId, ServiceRequest request) {
        if (request.category() == null || !isInstitutionCategory(request.category())) {
            throw new IllegalArgumentException("Choose an institutional or healthcare service category");
        }
        boolean categoryAllowed = categoryRepository.findByInstitution_Id(institutionId).stream()
                .anyMatch(allowed -> allowed.getCategory() == request.category());
        if (!categoryAllowed) {
            throw new ForbiddenException("This service category is not enabled for the institution");
        }
        String name = request.serviceType() == null ? "" : request.serviceType().trim();
        if (!StringUtils.hasText(name) || name.length() > 100) {
            throw new IllegalArgumentException("Service name is required and must not exceed 100 characters");
        }
        if (request.durationMinutes() != null && request.durationMinutes() < 1) {
            throw new IllegalArgumentException("Service duration must be at least one minute");
        }
        boolean duplicate = serviceId == null
                ? serviceRepository.existsByInstitution_IdAndServiceTypeIgnoreCase(institutionId, name)
                : serviceRepository.existsByInstitution_IdAndServiceTypeIgnoreCaseAndIdNot(
                        institutionId, name, serviceId);
        if (duplicate) throw new IllegalArgumentException("A service with this name already exists in the institution");
    }

    private void applyFields(ServiceEntity service, ServiceRequest request) {
        service.setCategory(request.category());
        service.setServiceType(request.serviceType().trim());
        if (request.durationMinutes() != null) service.setDurationMinutes(request.durationMinutes());
        service.setChargeInformation(StringUtils.hasText(request.chargeInformation())
                ? request.chargeInformation().trim() : null);
    }

    private static boolean isInstitutionCategory(ServiceCategory category) {
        return category == ServiceCategory.INSTITUTIONAL || category == ServiceCategory.HEALTHCARE;
    }

    private ServiceView view(ServiceEntity entity) {
        return new ServiceView(entity.getId(), entity.getCategory(), entity.getServiceType(),
                entity.getDurationMinutes(), entity.getChargeInformation(), entity.isActive());
    }
}
