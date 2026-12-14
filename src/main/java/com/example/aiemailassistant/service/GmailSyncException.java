package com.example.aiemailassistant.service;

/**
 * Thrown when calling the Gmail API fails (network error, quota/rate limit, or API rejection).
 */
public class GmailSyncException extends RuntimeException {

    public GmailSyncException(String message) {
        super(message);
    }

    public GmailSyncException(String message, Throwable cause) {
        super(message, cause);
    }
}
