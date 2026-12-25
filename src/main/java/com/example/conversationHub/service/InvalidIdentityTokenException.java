package com.example.conversationHub.service;

public class InvalidIdentityTokenException extends IllegalArgumentException {

    public InvalidIdentityTokenException(String message) {
        super(message);
    }
}
