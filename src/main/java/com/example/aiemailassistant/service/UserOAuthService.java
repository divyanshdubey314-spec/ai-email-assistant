package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.repository.AppUserRepository;
import com.example.aiemailassistant.security.TokenEncryptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages persistence of Google-authenticated users and their AES-256-GCM encrypted
 * OAuth2 refresh tokens (bound to {@code user.getId()} via GCM AAD).
 */
@Service
public class UserOAuthService {

    private static final Logger log = LoggerFactory.getLogger(UserOAuthService.class);

    private final AppUserRepository appUserRepository;
    private final TokenEncryptionService tokenEncryptionService;

    public UserOAuthService(
            AppUserRepository appUserRepository,
            TokenEncryptionService tokenEncryptionService
    ) {
        this.appUserRepository = appUserRepository;
        this.tokenEncryptionService = tokenEncryptionService;
    }

    /**
     * Upserts the {@link AppUser} by Google {@code sub} and stores an encrypted refresh token
     * if one was issued during the OAuth2 handshake.
     *
     * <p><b>Order of operations:</b> A new user is persisted first so PostgreSQL assigns its
     * primary key ({@code id}), which is then passed as GCM AAD when encrypting the refresh token.
     * If Google omits a refresh token on a subsequent login, any previously stored encrypted
     * token is preserved rather than overwritten with {@code null}.
     */
    @Transactional
    public AppUser upsertGoogleUser(
            String googleSub,
            String email,
            String displayName,
            String rawRefreshToken
    ) {
        if (googleSub == null || googleSub.isBlank()) {
            throw new IllegalArgumentException("Google sub claim must not be blank");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Google email claim must not be blank");
        }

        AppUser user = appUserRepository.findByGoogleSub(googleSub)
                .orElseGet(() -> new AppUser(email, googleSub, displayName));

        user.setEmail(email);
        user.setDisplayName(displayName);

        // Save first so newly created users receive a database-generated ID for AAD binding.
        user = appUserRepository.save(user);

        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String encrypted = tokenEncryptionService.encrypt(rawRefreshToken, user.getId());
            user.setEncryptedRefreshToken(encrypted);
            user = appUserRepository.save(user);
            log.info("Updated encrypted OAuth refresh token for userId={}", user.getId());
        } else {
            log.debug("No new refresh token provided on login for userId={}; preserving existing token", user.getId());
        }

        return user;
    }

    @Transactional(readOnly = true)
    public AppUser getRequiredUser(OAuth2User principal) {
        if (principal == null) {
            throw new GoogleAuthException("User is not authenticated");
        }
        String sub = principal.getAttribute("sub");
        if (sub == null || sub.isBlank()) {
            throw new GoogleAuthException("Authenticated principal is missing Google 'sub' claim");
        }
        return appUserRepository.findByGoogleSub(sub)
                .orElseThrow(() -> new GoogleAuthException("No registered user found; please sign in again"));
    }
}
