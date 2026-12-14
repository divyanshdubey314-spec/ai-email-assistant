package com.example.aiemailassistant.security;

import com.example.aiemailassistant.config.SecurityProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts and decrypts OAuth2 refresh tokens at rest using AES-256-GCM with AAD binding.
 *
 * <p><b>Why AES-256-GCM + AAD?</b>
 * <ul>
 *   <li><b>Authenticated encryption (AEAD):</b> Unlike AES-CBC or AES-ECB, GCM computes an
 *       authentication tag over the ciphertext so any database tampering or key mismatch is
 *       detected immediately via {@link javax.crypto.AEADBadTagException}.</li>
 *   <li><b>User-ID AAD binding (prevents confused-deputy / row-swap attacks):</b> Passing
 *       {@code "user:<userId>"} as Additional Authenticated Data binds the ciphertext
 *       cryptographically to a specific {@code AppUser.id} without storing the user ID inside
 *       the payload. If an encrypted token is copied into another user's row, decryption fails
 *       authentication.</li>
 *   <li><b>Fresh 96-bit IV per encryption:</b> A random 12-byte IV is generated per call via
 *       {@link SecureRandom} so encrypting the same refresh token twice produces distinct
 *       ciphertexts, preventing pattern leakage.</li>
 *   <li><b>Version prefix ({@code v1:}):</b> Stored payloads use {@code v1:<iv>:<ciphertext>},
 *       enabling future key rotation without breaking existing rows.</li>
 * </ul>
 */
@Service
public class TokenEncryptionService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32; // 256 bits
    private static final int IV_BYTES = 12;  // 96-bit IV recommended by NIST SP 800-38D for GCM
    private static final int TAG_BITS = 128; // 128-bit authentication tag
    private static final String CURRENT_VERSION = "v1";

    private final SecretKey secretKey;
    private final SecureRandom secureRandom;

    public TokenEncryptionService(SecurityProperties properties) {
        this.secretKey = parseAndValidateKey(properties.tokenEncryptionKey());
        this.secureRandom = new SecureRandom();
    }

    /**
     * Encrypts a plaintext token bound to {@code userId} via GCM AAD, returning
     * {@code v1:<base64-iv>:<base64-ciphertext-and-tag>}.
     */
    public String encrypt(String plaintext, long userId) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("Plaintext token must not be null or blank");
        }
        byte[] aad = buildUserAad(userId);

        byte[] iv = new byte[IV_BYTES];
        secureRandom.nextBytes(iv);

        try {
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad);
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            Base64.Encoder encoder = Base64.getEncoder();
            return CURRENT_VERSION + ":" + encoder.encodeToString(iv) + ":" + encoder.encodeToString(ciphertext);
        } catch (GeneralSecurityException ex) {
            throw new TokenEncryptionException("Failed to encrypt token", ex);
        }
    }

    /**
     * Decrypts a payload produced by {@link #encrypt(String, long)} and verifies it belongs
     * to the given {@code userId} via GCM AAD authentication.
     */
    public String decrypt(String encryptedPayload, long userId) {
        if (encryptedPayload == null || encryptedPayload.isBlank()) {
            throw new IllegalArgumentException("Encrypted token payload must not be null or blank");
        }
        byte[] aad = buildUserAad(userId);

        String[] parts = encryptedPayload.split(":");
        if (parts.length != 3 || !CURRENT_VERSION.equals(parts[0])) {
            throw new TokenEncryptionException("Unsupported or malformed encrypted token format");
        }

        try {
            Base64.Decoder decoder = Base64.getDecoder();
            byte[] iv = decoder.decode(parts[1]);
            byte[] ciphertext = decoder.decode(parts[2]);

            if (iv.length != IV_BYTES) {
                throw new TokenEncryptionException("Invalid IV length in encrypted token payload");
            }

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad);
            byte[] plaintextBytes = cipher.doFinal(ciphertext);
            return new String(plaintextBytes, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new TokenEncryptionException("Malformed Base64 in encrypted token payload", ex);
        } catch (GeneralSecurityException ex) {
            throw new TokenEncryptionException("Failed to decrypt or authenticate token", ex);
        }
    }

    private static byte[] buildUserAad(long userId) {
        if (userId <= 0) {
            throw new IllegalArgumentException("userId must be positive for AAD binding");
        }
        return ("user:" + userId).getBytes(StandardCharsets.UTF_8);
    }

    private static SecretKey parseAndValidateKey(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException(
                    "app.security.token-encryption-key (TOKEN_ENCRYPTION_KEY) must be configured as a Base64-encoded 32-byte key"
            );
        }

        final byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("TOKEN_ENCRYPTION_KEY is not valid Base64", ex);
        }

        if (keyBytes.length != KEY_BYTES) {
            throw new IllegalStateException(
                    "TOKEN_ENCRYPTION_KEY must decode to exactly 32 bytes (256 bits), got " + keyBytes.length
            );
        }

        return new SecretKeySpec(keyBytes, "AES");
    }
}
