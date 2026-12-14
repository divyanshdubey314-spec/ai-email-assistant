package com.example.aiemailassistant.security;

/**
 * Thrown when encrypting or decrypting sensitive tokens fails (e.g., invalid key,
 * malformed payload, or failed GCM authentication tag check indicating tampering).
 */
public class TokenEncryptionException extends RuntimeException {

    public TokenEncryptionException(String message) {
        super(message);
    }

    public TokenEncryptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
