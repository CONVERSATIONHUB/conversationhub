package com.example.conversationHub.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class IdentityNotificationException extends RuntimeException {

    public IdentityNotificationException(String message) {
        super(message);
    }

    public IdentityNotificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
