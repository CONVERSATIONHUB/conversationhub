package com.example.conversationHub.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class NotificationDeliveryUnavailableException extends IdentityNotificationException {

    public NotificationDeliveryUnavailableException() {
        super("Identity notification delivery is not configured");
    }
}
