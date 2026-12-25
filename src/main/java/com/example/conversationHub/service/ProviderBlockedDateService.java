package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ProviderBlockedDate;
import com.example.conversationHub.repository.ProviderBlockedDateRepository;
import com.example.conversationHub.web.dto.ProviderBlockedDateRequest;
import com.example.conversationHub.web.dto.ProviderBlockedDateView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class ProviderBlockedDateService {

    private final ProviderBlockedDateRepository blockedDateRepository;
    private final AvailabilityService availabilityService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public ProviderBlockedDateService(ProviderBlockedDateRepository blockedDateRepository,
                                      AvailabilityService availabilityService,
                                      CurrentUserService currentUserService,
                                      AuditService auditService) {
        this.blockedDateRepository = blockedDateRepository;
        this.availabilityService = availabilityService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ProviderBlockedDateView> list(Long providerId, String username) {
        AppUser actor = currentUserService.require(username);
        availabilityService.requireManagedProvider(actor, providerId);
        return blockedDateRepository.findByProviderIdOrderByBlockedDateAsc(providerId).stream()
                .map(ProviderBlockedDateView::from)
                .toList();
    }

    public ProviderBlockedDateView add(Long providerId, String username, ProviderBlockedDateRequest request) {
        AppUser actor = currentUserService.require(username);
        Provider provider = availabilityService.requireManagedProvider(actor, providerId);
        if (request.blockedDate() == null || request.blockedDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Unavailable date must be today or in the future");
        }
        if (blockedDateRepository.existsByProviderIdAndBlockedDate(providerId, request.blockedDate())) {
            throw new IllegalStateException("This date is already marked as unavailable");
        }

        ProviderBlockedDate entry = new ProviderBlockedDate();
        entry.setProvider(provider);
        entry.setBlockedDate(request.blockedDate());
        entry.setReason(StringUtils.hasText(request.reason()) ? request.reason().trim() : null);
        ProviderBlockedDate saved = blockedDateRepository.save(entry);
        auditService.record(actor, "PROVIDER_DATE_BLOCKED", "PROVIDER_BLOCKED_DATE", saved.getId());
        return ProviderBlockedDateView.from(saved);
    }

    public void remove(Long providerId, Long blockedDateId, String username) {
        AppUser actor = currentUserService.require(username);
        availabilityService.requireManagedProvider(actor, providerId);
        ProviderBlockedDate entry = blockedDateRepository.findByIdAndProviderId(blockedDateId, providerId)
                .orElseThrow(() -> new IllegalArgumentException("Blocked date not found"));
        blockedDateRepository.delete(entry);
        auditService.record(actor, "PROVIDER_DATE_UNBLOCKED", "PROVIDER_BLOCKED_DATE", blockedDateId);
    }
}
