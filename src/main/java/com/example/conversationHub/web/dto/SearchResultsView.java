package com.example.conversationHub.web.dto;

import java.util.List;

public record SearchResultsView(
        List<ServiceView> services,
        List<SearchProviderView> providers,
        List<InstitutionView> institutions,
        List<InstitutionView> institutionOptions,
        int totalCount
) {
}
