package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.AvailabilitySlot;
import com.example.conversationHub.domain.Booking;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.BookingStatus;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.web.dto.BookingReportRow;
import com.example.conversationHub.web.dto.InstitutionStatsView;
import com.example.conversationHub.web.dto.PlatformStatsView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ReportingService {

    private static final String CSV_HEADER = String.join(",",
            "id", "status", "institution", "provider", "service category", "service type",
            "seeker name", "seeker phone", "seeker email", "booking for other",
            "attendee name", "relationship", "start time", "end time", "submitted at",
            "decided at", "cancellation rule", "message");

    private final InstitutionRepository institutionRepository;
    private final ProviderRepository providerRepository;
    private final BookingRepository bookingRepository;
    private final CurrentUserService currentUserService;
    private final InstitutionAccessService accessService;

    public ReportingService(InstitutionRepository institutionRepository,
                            ProviderRepository providerRepository,
                            BookingRepository bookingRepository,
                            CurrentUserService currentUserService,
                            InstitutionAccessService accessService) {
        this.institutionRepository = institutionRepository;
        this.providerRepository = providerRepository;
        this.bookingRepository = bookingRepository;
        this.currentUserService = currentUserService;
        this.accessService = accessService;
    }

    public PlatformStatsView platformStats(String username) {
        AppUser admin = requireAdmin(username);

        Map<String, Long> institutionsByStatus = new LinkedHashMap<>();
        for (var status : com.example.conversationHub.domain.enums.InstitutionStatus.values()) {
            institutionsByStatus.put(status.name(), institutionRepository.countByStatus(status));
        }

        Map<String, Long> providersByCategory = new LinkedHashMap<>();
        for (ProviderRepository.CategoryCount row : providerRepository.countByServiceCategory()) {
            providersByCategory.put(row.getCategory() == null ? "UNKNOWN" : row.getCategory().name(),
                    row.getCount());
        }
        Map<String, Long> providersByStatus = new LinkedHashMap<>();
        for (var status : com.example.conversationHub.domain.enums.ProviderLifecycleStatus.values()) {
            providersByStatus.put(status.name(), providerRepository.countByLifecycleStatus(status));
        }

        Map<String, Long> bookingsByCategory = new LinkedHashMap<>();
        Map<String, Long> bookingsByStatus = new LinkedHashMap<>();
        Map<String, Map<String, Long>> byCategoryAndStatus = new LinkedHashMap<>();
        for (BookingRepository.CategoryStatusCount row : bookingRepository.countByServiceCategoryAndStatus()) {
            String category = row.getCategory() == null ? "UNKNOWN" : row.getCategory().name();
            String status = row.getStatus() == null ? "UNKNOWN" : row.getStatus().name();
            increment(bookingsByCategory, category);
            bookingsByStatus.merge(status, row.getCount(), Long::sum);
            byCategoryAndStatus.computeIfAbsent(category, key -> new LinkedHashMap<>());
            byCategoryAndStatus.get(category).merge(status, row.getCount(), Long::sum);
        }

        return new PlatformStatsView(
                institutionRepository.count(),
                providerRepository.count(),
                providerRepository.countByInstitutionIsNullAndRegisteredBy_Id(admin.getId()),
                bookingRepository.count(),
                institutionsByStatus,
                providersByCategory,
                providersByStatus,
                bookingsByCategory,
                bookingsByStatus,
                byCategoryAndStatus
        );
    }

    public InstitutionStatsView institutionStats(Long institutionId, String username) {
        AppUser actor = currentUserService.require(username);
        requireInstitutionViewer(institutionId, username);
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new IllegalArgumentException("Institution not found"));
        List<Booking> bookings = visibleInstitutionBookings(institutionId, actor);

        long approvals = 0;
        long rejections = 0;
        long noShows = 0;
        long pending = 0;
        Map<String, Long> byCategory = new LinkedHashMap<>();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (Booking booking : bookings) {
            BookingStatus status = booking.getStatus();
            if (status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED
                    || status == BookingStatus.NO_SHOW) {
                approvals++;
            }
            if (status == BookingStatus.REJECTED) {
                rejections++;
            }
            if (status == BookingStatus.NO_SHOW) {
                noShows++;
            }
            if (status == BookingStatus.PENDING) {
                pending++;
            }
            increment(byCategory, booking.getProviderOffering() != null
                    ? booking.getProviderOffering().getCategory().name()
                    : categoryOf(booking.getService()));
            increment(byStatus, statusOf(booking));
        }

        return new InstitutionStatsView(
                institution.getId(),
                institution.getName(),
                bookings.size(),
                approvals,
                rejections,
                noShows,
                pending,
                byCategory,
                byStatus
        );
    }

    public List<BookingReportRow> institutionBookingRows(Long institutionId, String username) {
        AppUser actor = currentUserService.require(username);
        requireInstitutionViewer(institutionId, username);
        return visibleInstitutionBookings(institutionId, actor).stream()
                .map(booking -> toRow(booking, maySeeSeekerContact(institutionId, booking, actor)))
                .toList();
    }

    public String platformAggregateCsv(String username) {
        PlatformStatsView stats = platformStats(username);
        StringBuilder csv = new StringBuilder("metric,category,status,count\n");
        appendCounts(csv, "institutions", null, stats.institutionsByStatus());
        appendCounts(csv, "providers", "category", stats.providersByCategory());
        appendCounts(csv, "providers", "lifecycle", stats.providersByStatus());
        appendCounts(csv, "bookings", null, stats.bookingsByStatus());
        stats.bookingsByCategoryAndStatus().forEach((category, statuses) ->
                appendCounts(csv, "bookings", category, statuses));
        return csv.toString();
    }

    public String institutionBookingsCsv(Long institutionId, String username) {
        AppUser actor = currentUserService.require(username);
        requireInstitutionExporter(institutionId, username);
        return toCsv(visibleInstitutionBookings(institutionId, actor).stream()
                .map(booking -> toRow(booking, maySeeSeekerContact(institutionId, booking, actor)))
                .toList());
    }

    /**
     * Institution reports obey the same provider scope as booking views and schedules.
     * Main Admin retains read-only platform visibility.
     */
    private List<Booking> visibleInstitutionBookings(Long institutionId, AppUser actor) {
        List<Booking> bookings = bookingRepository.findByProvider_Institution_Id(institutionId);
        InstitutionMembership membership = accessService.findMembership(institutionId, actor.getId());
        if (membership == null || !membership.isActive()) {
            throw new ForbiddenException("Institution membership is required");
        }
        return bookings.stream()
                .filter(booking -> accessService.canAccessProvider(membership, actor, booking.getProvider()))
                .toList();
    }

    /** Seeker contact details in reports are limited to the assigned approver or provider. */
    private boolean maySeeSeekerContact(Long institutionId, Booking booking, AppUser actor) {
        return accessService.hasProviderPermission(institutionId, booking.getProvider(), actor,
                        InstitutionPermission.BOOKING_DECIDE);
    }

    private AppUser requireAdmin(String username) {
        AppUser actor = currentUserService.require(username);
        if (actor.getAccountType() != AccountType.MAIN_ADMIN) {
            throw new ForbiddenException("Main administrator access is required");
        }
        return actor;
    }

    private void requireInstitutionViewer(Long institutionId, String username) {
        if (institutionId == null) {
            throw new IllegalArgumentException("Institution id is required");
        }
        accessService.require(institutionId, username, InstitutionPermission.REPORT_VIEW);
    }

    private void requireInstitutionExporter(Long institutionId, String username) {
        if (institutionId == null) {
            throw new IllegalArgumentException("Institution id is required");
        }
        accessService.require(institutionId, username, InstitutionPermission.REPORT_EXPORT);
    }

    private BookingReportRow toRow(Booking booking, boolean includeSeekerContact) {
        Provider provider = booking.getProvider();
        ServiceEntity service = booking.getService();
        AppUser seeker = booking.getSeeker();
        AvailabilitySlot slot = booking.getSlot();
        return new BookingReportRow(
                booking.getId(),
                statusOf(booking),
                provider == null || provider.getInstitution() == null
                        ? null : provider.getInstitution().getName(),
                provider == null ? null : provider.getName(),
                booking.getProviderOffering() != null ? booking.getProviderOffering().getCategory().name()
                        : categoryOf(service),
                booking.getProviderOffering() != null ? booking.getProviderOffering().getName()
                        : service == null ? null : service.getServiceType(),
                includeSeekerContact && seeker != null ? seeker.getName() : null,
                includeSeekerContact && seeker != null ? seeker.getPhone() : null,
                includeSeekerContact && seeker != null ? seeker.getEmail() : null,
                booking.isBookingForOther(),
                booking.getAttendeeName(),
                booking.getRelationship(),
                slot == null ? null : slot.getStartTime(),
                slot == null ? null : slot.getEndTime(),
                booking.getSubmittedAt(),
                booking.getDecidedAt(),
                booking.getCancellationRule(),
                includeSeekerContact ? booking.getMessage() : null
        );
    }

    private String categoryOf(ServiceEntity service) {
        return service == null || service.getCategory() == null ? "UNKNOWN" : service.getCategory().name();
    }

    private String statusOf(Booking booking) {
        return booking.getStatus() == null ? "UNKNOWN" : booking.getStatus().name();
    }

    private void increment(Map<String, Long> counts, String key) {
        counts.merge(key, 1L, Long::sum);
    }

    private void appendCounts(StringBuilder csv, String metric, String category,
                              Map<String, Long> counts) {
        counts.forEach((status, count) -> csv.append(metric).append(',')
                .append(escape(category)).append(',')
                .append(escape(status)).append(',')
                .append(count).append('\n'));
    }

    private String toCsv(List<BookingReportRow> rows) {
        StringBuilder csv = new StringBuilder(CSV_HEADER);
        for (BookingReportRow row : rows) {
            List<Object> fields = new ArrayList<>();
            fields.add(row.id());
            fields.add(row.status());
            fields.add(row.institutionName());
            fields.add(row.providerName());
            fields.add(row.serviceCategory());
            fields.add(row.serviceType());
            fields.add(row.seekerName());
            fields.add(row.seekerPhone());
            fields.add(row.seekerEmail());
            fields.add(row.bookingForOther());
            fields.add(row.attendeeName());
            fields.add(row.relationship());
            fields.add(row.startTime());
            fields.add(row.endTime());
            fields.add(row.submittedAt());
            fields.add(row.decidedAt());
            fields.add(row.cancellationRule());
            fields.add(row.message());
            csv.append('\n');
            for (int i = 0; i < fields.size(); i++) {
                if (i > 0) {
                    csv.append(',');
                }
                csv.append(escape(fields.get(i)));
            }
        }
        return csv.toString();
    }

    private String escape(Object value) {
        String text = value == null ? "" : value.toString();
        return '"' + text.replace("\"", "\"\"") + '"';
    }
}
