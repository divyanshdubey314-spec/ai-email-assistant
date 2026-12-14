package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.security.TokenEncryptionException;
import com.example.aiemailassistant.security.TokenEncryptionService;
import com.google.auth.oauth2.UserCredentials;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * Builds and refreshes Google {@link UserCredentials} from a user's encrypted refresh token.
 *
 * <p><b>Why refresh via stored encrypted refresh tokens instead of only in-memory OAuth2 clients?</b>
 * Spring Security's default {@code InMemoryOAuth2AuthorizedClientService} loses tokens on server
 * restart, and access tokens expire after ~1 hour. Decrypting the PostgreSQL-stored refresh token
 * with user-ID AAD binding lets us mint fresh access tokens reliably across sessions.
 */
@Service
public class GoogleCredentialService {

    private static final Logger log = LoggerFactory.getLogger(GoogleCredentialService.class);
    private static final String GOOGLE_REGISTRATION_ID = "google";

    private final ClientRegistrationRepository clientRegistrationRepository;
    private final TokenEncryptionService tokenEncryptionService;
    private final UserCredentialsFactory credentialsFactory;

    @Autowired
    public GoogleCredentialService(
            ClientRegistrationRepository clientRegistrationRepository,
            TokenEncryptionService tokenEncryptionService
    ) {
        this(clientRegistrationRepository, tokenEncryptionService,
                (clientId, clientSecret, refreshToken) -> UserCredentials.newBuilder()
                        .setClientId(clientId)
                        .setClientSecret(clientSecret)
                        .setRefreshToken(refreshToken)
                        .build());
    }

    /**
     * Package-private constructor allowing unit tests to inject a mocked {@link UserCredentialsFactory}.
     */
    GoogleCredentialService(
            ClientRegistrationRepository clientRegistrationRepository,
            TokenEncryptionService tokenEncryptionService,
            UserCredentialsFactory credentialsFactory
    ) {
        this.clientRegistrationRepository = clientRegistrationRepository;
        this.tokenEncryptionService = tokenEncryptionService;
        this.credentialsFactory = credentialsFactory;
    }

    /**
     * Decrypts the user's refresh token (bound to {@code user.getId()}) and ensures a fresh
     * access token is available.
     */
    public UserCredentials getRefreshedCredentials(AppUser user) {
        if (user == null || user.getId() == null) {
            throw new GoogleAuthException("User must be persisted before obtaining Google credentials");
        }

        String encryptedToken = user.getEncryptedRefreshToken();
        if (encryptedToken == null || encryptedToken.isBlank()) {
            throw new GoogleAuthException(
                    "No Google refresh token stored; please sign out and sign in again to grant offline access"
            );
        }

        final String refreshToken;
        try {
            refreshToken = tokenEncryptionService.decrypt(encryptedToken, user.getId());
        } catch (TokenEncryptionException ex) {
            throw new GoogleAuthException("Stored Google refresh token could not be decrypted; please sign in again", ex);
        }

        ClientRegistration googleReg = clientRegistrationRepository.findByRegistrationId(GOOGLE_REGISTRATION_ID);
        if (googleReg == null) {
            throw new GoogleAuthException("Google OAuth2 client registration is not configured");
        }

        UserCredentials credentials = credentialsFactory.create(
                googleReg.getClientId(),
                googleReg.getClientSecret(),
                refreshToken
        );

        try {
            credentials.refreshIfExpired();
            log.debug("Verified fresh Google access token for userId={}", user.getId());
            return credentials;
        } catch (IOException ex) {
            log.warn("Failed to refresh Google access token for userId={}: {}", user.getId(), ex.getMessage());
            throw new GoogleAuthException("Failed to refresh Google access token; please sign in again", ex);
        }
    }

    /**
     * Forces an immediate token refresh (e.g., if an API call unexpectedly returns HTTP 401).
     */
    public UserCredentials forceRefresh(UserCredentials credentials, long userId) {
        try {
            credentials.refresh();
            log.info("Forced Google access token refresh succeeded for userId={}", userId);
            return credentials;
        } catch (IOException ex) {
            log.warn("Forced Google access token refresh failed for userId={}: {}", userId, ex.getMessage());
            throw new GoogleAuthException("Google session expired or was revoked; please sign in again", ex);
        }
    }

    @FunctionalInterface
    interface UserCredentialsFactory {
        UserCredentials create(String clientId, String clientSecret, String refreshToken);
    }
}
