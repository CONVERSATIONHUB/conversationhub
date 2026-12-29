package com.example.conversationHub;

import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.NotificationDeliveryUnavailableException;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "app.identity.verification.enabled=true")
@ActiveProfiles("test")
@Transactional
class IdentityVerificationEnabledFailSafeTest {

    @Autowired private SeekerRegistrationService registrationService;
    @Autowired private IdentityService identityService;

    @Test
    void missingDeliveryConfigurationFailsClosed() {
        String phone = "+255799900011";
        assertThatThrownBy(() -> registrationService.registerWithVerification(
                new RegisterSeekerRequest("Fail Safe Seeker", phone, "failsafe@example.test",
                        "StrongPass123!", LanguageCode.EN, true)))
                .isInstanceOf(NotificationDeliveryUnavailableException.class);
        assertThatThrownBy(() -> identityService.forgotPassword(phone))
                .isInstanceOf(NotificationDeliveryUnavailableException.class);
    }
}
