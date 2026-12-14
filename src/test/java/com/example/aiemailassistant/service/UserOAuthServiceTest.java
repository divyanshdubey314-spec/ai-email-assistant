package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.repository.AppUserRepository;
import com.example.aiemailassistant.security.TokenEncryptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserOAuthServiceTest {

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private TokenEncryptionService tokenEncryptionService;

    private UserOAuthService userOAuthService;

    @BeforeEach
    void setUp() {
        userOAuthService = new UserOAuthService(appUserRepository, tokenEncryptionService);
    }

    @Test
    void newUserIsSavedFirstToObtainIdThenRefreshTokenIsEncryptedWithUserIdAad() {
        when(appUserRepository.findByGoogleSub("sub-123")).thenReturn(Optional.empty());
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(inv -> {
            AppUser u = inv.getArgument(0);
            if (u.getId() == null) {
                setId(u, 42L);
            }
            return u;
        });
        when(tokenEncryptionService.encrypt("raw-refresh-token", 42L)).thenReturn("v1:iv:cipher");

        AppUser saved = userOAuthService.upsertGoogleUser("sub-123", "alice@example.com", "Alice", "raw-refresh-token");

        assertThat(saved.getId()).isEqualTo(42L);
        assertThat(saved.getEncryptedRefreshToken()).isEqualTo("v1:iv:cipher");
        verify(tokenEncryptionService).encrypt("raw-refresh-token", 42L);
    }

    @Test
    void existingRefreshTokenIsPreservedWhenGoogleOmitsRefreshTokenOnLaterLogin() {
        AppUser existing = new AppUser("alice@example.com", "sub-123", "Alice");
        setId(existing, 7L);
        existing.setEncryptedRefreshToken("v1:old-iv:old-cipher");

        when(appUserRepository.findByGoogleSub("sub-123")).thenReturn(Optional.of(existing));
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        AppUser updated = userOAuthService.upsertGoogleUser("sub-123", "alice@example.com", "Alice Updated", null);

        assertThat(updated.getEncryptedRefreshToken()).isEqualTo("v1:old-iv:old-cipher");
        verify(tokenEncryptionService, never()).encrypt(any(), any(Long.class));
    }

    @Test
    void getRequiredUserThrowsWhenPrincipalMissingOrUnknown() {
        assertThatThrownBy(() -> userOAuthService.getRequiredUser(null))
                .isInstanceOf(GoogleAuthException.class);

        OAuth2User principal = new DefaultOAuth2User(List.of(), Map.of("sub", "missing-sub"), "sub");
        when(appUserRepository.findByGoogleSub("missing-sub")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userOAuthService.getRequiredUser(principal))
                .isInstanceOf(GoogleAuthException.class);
    }

    private static void setId(AppUser user, Long id) {
        try {
            Field idField = AppUser.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(user, id);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
