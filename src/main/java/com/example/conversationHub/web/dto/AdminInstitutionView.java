package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionStatus;
import com.example.conversationHub.domain.enums.InstitutionType;

import java.time.LocalDateTime;

/**
 * Main Admin institution governance view.
 * Excludes manager/staff personal identity and private contact details.
 */
public record AdminInstitutionView(
        Long id,
        String name,
        InstitutionType type,
        String location,
        String country,
        String region,
        InstitutionStatus status,
        LocalDateTime createdAt
) {
}
