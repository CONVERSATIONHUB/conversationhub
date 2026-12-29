package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.ServiceCategory;

import java.util.List;

/** Public directory information only. Internal contacts, managers and operational fields stay private. */
public record PublicInstitutionView(
        Long id,
        String name,
        InstitutionType type,
        String location,
        List<ServiceCategory> serviceCategories
) {
}
