package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.Booking;
import com.example.conversationHub.domain.enums.BookingStatus;

import java.time.LocalDateTime;

/** Minimum appointment data needed to perform separately authorized institution actions. */
public record InstitutionBookingActionView(
        Long id,
        BookingStatus status,
        String providerName,
        String serviceType,
        LocalDateTime startTime,
        LocalDateTime endTime,
        LocalDateTime expiresAt,
        boolean canDecide,
        boolean canCancel
) {
    public static InstitutionBookingActionView from(Booking booking, boolean canDecide,
                                                    boolean canCancel) {
        return new InstitutionBookingActionView(
                booking.getId(), booking.getStatus(),
                booking.getProvider() == null ? null : booking.getProvider().getName(),
                booking.getProviderOffering() != null ? booking.getProviderOffering().getName()
                        : booking.getService() == null ? null : booking.getService().getServiceType(),
                booking.getSlot() == null ? null : booking.getSlot().getStartTime(),
                booking.getSlot() == null ? null : booking.getSlot().getEndTime(),
                booking.getExpiresAt(), canDecide, canCancel);
    }
}
