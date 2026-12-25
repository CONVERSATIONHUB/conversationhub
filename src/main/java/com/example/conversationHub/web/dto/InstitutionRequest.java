package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.ServiceCategory;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record InstitutionRequest(
        @NotBlank(message = "Institution name is required")
        @Size(max = 200, message = "Institution name must not exceed 200 characters")
        String name,

        @NotNull(message = "Institution type is required")
        InstitutionType type,

        @Size(max = 200, message = "Location must not exceed 200 characters")
        String location,

        @Size(max = 100, message = "Country must not exceed 100 characters")
        String country,

        @Size(max = 100, message = "Region must not exceed 100 characters")
        String region,

        @Size(max = 30, message = "Contact phone must not exceed 30 characters")
        @Pattern(regexp = "^[0-9+()\\-\\s]{7,30}$", message = "Contact phone number format is invalid")
        String contactPhone,

        @Email(message = "Contact email format is invalid")
        @Size(max = 150, message = "Contact email must not exceed 150 characters")
        String contactEmail,

        @Size(max = 255, message = "Contact address must not exceed 255 characters")
        String contactAddress,

        Set<ServiceCategory> serviceCategories
) {
}
