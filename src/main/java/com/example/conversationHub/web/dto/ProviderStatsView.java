package com.example.conversationHub.web.dto;

public record ProviderStatsView(
        long totalBookings,
        long pendingBookings,
        long confirmedBookings,
        long completedBookings,
        long rejectedBookings,
        long cancelledBookings,
        long noShowBookings,
        long expiredBookings,
        long activeOfferings,
        long upcomingSlots
) {
}
