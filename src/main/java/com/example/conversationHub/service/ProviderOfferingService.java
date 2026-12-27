package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ProviderServiceOffering;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.ProviderServiceOfferingRepository;
import com.example.conversationHub.web.dto.ProviderOfferingRequest;
import com.example.conversationHub.web.dto.ProviderOfferingView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

/**
 * Manages provider-owned service offerings and pricing rules.
 * Independent providers are restricted to COUNSELLING_COMFORTING and PASTORAL, and
 * PASTORAL services are always free.
 */
@Service
@Transactional
public class ProviderOfferingService {

    private final ProviderServiceOfferingRepository offeringRepository;
    private final ProviderRepository providerRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public ProviderOfferingService(ProviderServiceOfferingRepository offeringRepository,
                                   ProviderRepository providerRepository,
                                   CurrentUserService currentUserService,
                                   AuditService auditService) {
        this.offeringRepository = offeringRepository;
        this.providerRepository = providerRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ProviderOfferingView> listOwnOfferings(String username) {
        Provider provider = requireOwnProvider(currentUserService.require(username));
        return offeringRepository.findByProviderIdOrderByNameAsc(provider.getId()).stream()
                .map(ProviderOfferingView::from)
                .toList();
    }

    public ProviderOfferingView createOffering(String username, ProviderOfferingRequest request) {
        AppUser actor = currentUserService.require(username);
        Provider provider = requireOwnProvider(actor);
        validateCategoryAndPricing(provider, request);

        ProviderServiceOffering offering = new ProviderServiceOffering();
        offering.setProvider(provider);
        offering.setBaseService(provider.getService());
        apply(offering, request);
        // Unverified providers may prepare draft offerings; only a verified provider may publish.
        boolean active = Boolean.TRUE.equals(request.active());
        if (active) {
            requireApprovedProvider(provider);
        }
        offering.setActive(active);

        ProviderServiceOffering saved = offeringRepository.save(offering);
        auditService.record(actor, "PROVIDER_OFFERING_CREATED", "PROVIDER_SERVICE", saved.getId());
        return ProviderOfferingView.from(saved);
    }

    public ProviderOfferingView updateOffering(String username, Long offeringId,
                                               ProviderOfferingRequest request) {
        AppUser actor = currentUserService.require(username);
        Provider provider = requireOwnProvider(actor);
        ProviderServiceOffering offering = offeringRepository.findByIdAndProviderId(offeringId, provider.getId())
                .orElseThrow(() -> new ForbiddenException("You can only modify your own services"));
        validateCategoryAndPricing(provider, request);

        apply(offering, request);
        if (request.active() != null) {
            if (request.active()) {
                requireApprovedProvider(provider);
            }
            offering.setActive(request.active());
        } else if (offering.isActive()) {
            requireApprovedProvider(provider);
        }
        ProviderServiceOffering saved = offeringRepository.save(offering);
        auditService.record(actor, "PROVIDER_OFFERING_UPDATED", "PROVIDER_SERVICE", saved.getId());
        return ProviderOfferingView.from(saved);
    }

    public ProviderOfferingView setOfferingActive(String username, Long offeringId, boolean active) {
        AppUser actor = currentUserService.require(username);
        Provider provider = requireOwnProvider(actor);
        if (active) {
            requireApprovedProvider(provider);
        }
        ProviderServiceOffering offering = offeringRepository.findByIdAndProviderId(offeringId, provider.getId())
                .orElseThrow(() -> new ForbiddenException("You can only modify your own services"));
        offering.setActive(active);
        ProviderServiceOffering saved = offeringRepository.save(offering);
        auditService.record(actor, active ? "PROVIDER_OFFERING_ACTIVATED" : "PROVIDER_OFFERING_DEACTIVATED",
                "PROVIDER_SERVICE", saved.getId());
        return ProviderOfferingView.from(saved);
    }

    private void apply(ProviderServiceOffering offering, ProviderOfferingRequest request) {
        offering.setName(request.name().trim());
        offering.setDescription(StringUtils.hasText(request.description()) ? request.description().trim() : null);
        offering.setCategory(request.category());
        offering.setDurationMinutes(request.durationMinutes());
        if (request.category() == ServiceCategory.PASTORAL || request.freeService()) {
            offering.setFreeService(true);
            offering.setPrice(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        } else {
            offering.setFreeService(false);
            offering.setPrice(request.price().setScale(2, RoundingMode.HALF_UP));
        }
        String currency = StringUtils.hasText(request.currency())
                ? request.currency().trim().toUpperCase(Locale.ROOT) : "TZS";
        offering.setCurrency(currency);
    }

    private void validateCategoryAndPricing(Provider provider, ProviderOfferingRequest request) {
        if (request.category() == null) {
            throw new IllegalArgumentException("Service category is required");
        }
        if (provider.getInstitution() == null
                && request.category() != ServiceCategory.COUNSELLING_COMFORTING
                && request.category() != ServiceCategory.PASTORAL) {
            throw new IllegalArgumentException(
                    "Independent providers may only offer counselling or pastoral services");
        }
        if (request.category() == ServiceCategory.PASTORAL) {
            if (!request.freeService()
                    || (request.price() != null && request.price().compareTo(BigDecimal.ZERO) > 0)) {
                throw new IllegalArgumentException("Pastoral appointments must be free");
            }
            return;
        }
        if (!request.freeService()) {
            if (request.price() == null || request.price().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Paid services must have a price greater than zero");
            }
            if (!StringUtils.hasText(request.currency())) {
                throw new IllegalArgumentException("Currency is required for paid services");
            }
        }
    }

    private Provider requireOwnProvider(AppUser actor) {
        if (actor.getAccountType() != AccountType.INDEPENDENT_PROVIDER
                && actor.getAccountType() != AccountType.INSTITUTIONAL_PROVIDER) {
            throw new ForbiddenException("Only provider accounts can manage service offerings");
        }
        Provider provider = providerRepository.findByUserId(actor.getId())
                .orElseThrow(() -> new IllegalArgumentException("No provider profile for this account"));
        requireOperationalProvider(provider);
        return provider;
    }

    private void requireApprovedProvider(Provider provider) {
        if (!provider.isActive()
                || provider.getLifecycleStatus() != com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE) {
            throw new IllegalStateException("Provider must be active before publishing services");
        }
    }

    private void requireOperationalProvider(Provider provider) {
        if (!provider.isActive()
                || provider.getLifecycleStatus()
                != com.example.conversationHub.domain.enums.ProviderLifecycleStatus.ACTIVE) {
            throw new IllegalStateException("Provider must be active to manage services");
        }
    }
}
