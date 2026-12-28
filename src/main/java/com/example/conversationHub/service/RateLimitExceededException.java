package com.example.conversationHub.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
public class RateLimitExceededException extends RuntimeException {
    private final long retryAfterSeconds;

    public RateLimitExceededException() {
        this(60);
    }

    public RateLimitExceededException(long retryAfterSeconds) {
        super("Too many requests. Please try again in " + Math.max(1, retryAfterSeconds) + " seconds.");
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
