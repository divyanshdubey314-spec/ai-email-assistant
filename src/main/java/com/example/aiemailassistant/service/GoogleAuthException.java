package com.example.aiemailassistant.service;

/**
 * Thrown when Google OAuth credentials are missing, expired/revoked, or cannot be refreshed.
 */
public class GoogleAuthException extends RuntimeException {

    public GoogleAuthException(String message) {
        super(message);
    }

    public GoogleAuthException(String message, Throwable cause) {
        super(message, cause);
    }
}
