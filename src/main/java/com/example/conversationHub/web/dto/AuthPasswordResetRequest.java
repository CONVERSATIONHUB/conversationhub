package com.example.conversationHub.web.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthPasswordResetRequest(
        @NotBlank(message = "{validation.token.required}")
        @JsonAlias({"resetToken", "reset_token"})
        String token,

        @NotBlank(message = "{validation.password.required}")
        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        @JsonAlias("password")
        String newPassword
) {
}
