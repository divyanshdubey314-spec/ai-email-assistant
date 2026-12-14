package com.example.aiemailassistant.security;

import com.example.aiemailassistant.config.SecurityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenEncryptionServiceTest {

    // 32-byte test key (Base64 encoded)
    private static final String VALID_TEST_KEY =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    private static final long USER_ID_1 = 101L;
    private static final long USER_ID_2 = 202L;

    private TokenEncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        encryptionService = new TokenEncryptionService(new SecurityProperties(VALID_TEST_KEY));
    }

    @Test
    void encryptAndDecryptRoundTripSucceeds() {
        String refreshToken = "1//0gFakeRefreshTokenExampleXYZ";

        String encrypted = encryptionService.encrypt(refreshToken, USER_ID_1);
        String decrypted = encryptionService.decrypt(encrypted, USER_ID_1);

        assertThat(encrypted).startsWith("v1:");
        assertThat(encrypted).doesNotContain(refreshToken);
        assertThat(decrypted).isEqualTo(refreshToken);
    }

    @Test
    void encryptingSameTokenTwiceProducesDifferentCiphertextsDueToRandomIv() {
        String refreshToken = "1//0gSameTokenDifferentIv";

        String first = encryptionService.encrypt(refreshToken, USER_ID_1);
        String second = encryptionService.encrypt(refreshToken, USER_ID_1);

        assertThat(first).isNotEqualTo(second);
        assertThat(encryptionService.decrypt(first, USER_ID_1)).isEqualTo(refreshToken);
        assertThat(encryptionService.decrypt(second, USER_ID_1)).isEqualTo(refreshToken);
    }

    @Test
    void tokenEncryptedForOneUserCannotBeDecryptedForDifferentUserDueToAadBinding() {
        String refreshToken = "1//0gUser1SecretRefreshToken";
        String encryptedForUser1 = encryptionService.encrypt(refreshToken, USER_ID_1);

        assertThatThrownBy(() -> encryptionService.decrypt(encryptedForUser1, USER_ID_2))
                .isInstanceOf(TokenEncryptionException.class);
    }

    @Test
    void nonPositiveUserIdIsRejectedForAadBinding() {
        assertThatThrownBy(() -> encryptionService.encrypt("1//0gToken", 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> encryptionService.decrypt("v1:abc:def", -1L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tamperedCiphertextFailsGcmAuthentication() {
        String encrypted = encryptionService.encrypt("1//0gSecretRefreshToken", USER_ID_1);
        String[] parts = encrypted.split(":");

        // Flip a character in the ciphertext portion
        String ciphertext = parts[2];
        char flippedChar = ciphertext.charAt(0) == 'A' ? 'B' : 'A';
        String tampered = parts[0] + ":" + parts[1] + ":" + flippedChar + ciphertext.substring(1);

        assertThatThrownBy(() -> encryptionService.decrypt(tampered, USER_ID_1))
                .isInstanceOf(TokenEncryptionException.class);
    }

    @Test
    void wrongKeyCannotDecryptPayload() {
        String encrypted = encryptionService.encrypt("1//0gSecretRefreshToken", USER_ID_1);

        String otherKey = Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes());
        TokenEncryptionService otherService = new TokenEncryptionService(new SecurityProperties(otherKey));

        assertThatThrownBy(() -> otherService.decrypt(encrypted, USER_ID_1))
                .isInstanceOf(TokenEncryptionException.class);
    }

    @Test
    void missingOrShortKeyIsRejectedAtStartup() {
        assertThatThrownBy(() -> new TokenEncryptionService(new SecurityProperties("")))
                .isInstanceOf(IllegalStateException.class);

        String shortKey = Base64.getEncoder().encodeToString("too-short".getBytes());
        assertThatThrownBy(() -> new TokenEncryptionService(new SecurityProperties(shortKey)))
                .isInstanceOf(IllegalStateException.class);
    }
}
