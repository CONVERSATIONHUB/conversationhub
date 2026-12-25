package com.example.conversationHub.repository;

import com.example.conversationHub.domain.ProviderVerificationDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProviderVerificationDocumentRepository extends JpaRepository<ProviderVerificationDocument, Long> {
    List<ProviderVerificationDocument> findByProviderIdOrderByUploadedAtDesc(Long providerId);

    Optional<ProviderVerificationDocument> findByIdAndProviderId(Long id, Long providerId);
}
