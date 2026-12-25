package com.example.conversationHub.web.dto;

import com.example.conversationHub.domain.ProviderVerificationDocument;

import java.time.LocalDateTime;

public record VerificationDocumentView(
        Long id,
        Long providerId,
        String originalFilename,
        String contentType,
        Long sizeBytes,
        LocalDateTime uploadedAt
) {
    public static VerificationDocumentView from(ProviderVerificationDocument doc) {
        return new VerificationDocumentView(
                doc.getId(),
                doc.getProvider().getId(),
                doc.getOriginalFilename(),
                doc.getContentType(),
                doc.getSizeBytes(),
                doc.getUploadedAt()
        );
    }
}
