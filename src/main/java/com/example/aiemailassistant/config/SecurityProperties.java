package com.example.aiemailassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security configuration properties bound from {@code app.security.*}.
 *
 * @param tokenEncryptionKey Base64-encoded 256-bit (32-byte) AES key used to encrypt
 *                           OAuth refresh tokens before storing them in PostgreSQL.
 */
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(String tokenEncryptionKey) {
}
