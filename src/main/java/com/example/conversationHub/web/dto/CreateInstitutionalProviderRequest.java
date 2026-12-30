package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.ServiceMode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Institution-owned provider record; deliberately contains no account or credential fields. */
public record CreateInstitutionalProviderRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 150, message = "Name must not exceed 150 characters")
        String name,

        @NotNull(message = "Service is required")
        Long serviceId,

        @Size(max = 200, message = "Specialisation must not exceed 200 characters")
        String specialisation,

        @NotNull(message = "Service mode is required")
        ServiceMode serviceMode,

        @NotNull(message = "Response deadline is required")
        @Min(value = 1, message = "Response deadline must be at least 1 hour")
        Integer responseDeadlineHours,

        @NotBlank(message = "Cancellation rule is required")
        @Size(max = 500, message = "Cancellation rule must not exceed 500 characters")
        String cancellationRule,

        @NotBlank(message = "Location is required")
        @Size(max = 200, message = "Location must not exceed 200 characters")
        String location,

        @Min(value = 0, message = "Minimum lead time cannot be negative")
        Integer minLeadTimeHours,

        @Min(value = 0, message = "Cancellation cutoff cannot be negative")
        Integer cancellationCutoffHours,

        @Size(max = 500, message = "No-show rule must not exceed 500 characters")
        String noShowRule,

        @Min(value = 0, message = "No-show restriction cannot be negative")
        Integer noShowRestrictionHours,

        @Size(max = 2000, message = "Public description must not exceed 2000 characters")
        String publicDescription,

        @Min(value = 0, message = "Experience years cannot be negative")
        Integer experienceYears
) {
    /** Backward-compatible constructor for existing institutional API callers. */
    public CreateInstitutionalProviderRequest(String name, Long serviceId, String specialisation,
                                              ServiceMode serviceMode, Integer responseDeadlineHours,
                                              String cancellationRule, String location,
                                              Integer minLeadTimeHours, Integer cancellationCutoffHours,
                                              String noShowRule, Integer noShowRestrictionHours) {
        this(name, serviceId, specialisation, serviceMode, responseDeadlineHours, cancellationRule,
                location, minLeadTimeHours, cancellationCutoffHours, noShowRule,
                noShowRestrictionHours, null, null);
    }
}
