package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminIndependentProviderRegistrationRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Pattern(regexp = "^[0-9+()\\-\\s]{7,30}$") String phone,
        @Email @Size(max = 150) String email,
        @NotNull LanguageCode languageCode,
        @NotNull ServiceCategory category
) {
}
