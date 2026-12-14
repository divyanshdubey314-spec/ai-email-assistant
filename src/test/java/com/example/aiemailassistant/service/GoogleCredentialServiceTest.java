package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.security.TokenEncryptionException;
import com.example.aiemailassistant.security.TokenEncryptionService;
import com.google.auth.oauth2.UserCredentials;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.io.IOException;
import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleCredentialServiceTest {

    @Mock
    private ClientRegistrationRepository clientRegistrationRepository;

    @Mock
    private TokenEncryptionService tokenEncryptionService;

    @Mock
    private GoogleCredentialService.UserCredentialsFactory credentialsFactory;

    private GoogleCredentialService service;
    private AppUser user;

    @BeforeEach
    void setUp() {
        service = new GoogleCredentialService(clientRegistrationRepository, tokenEncryptionService, credentialsFactory);
        user = new AppUser("alice@example.com", "sub-1", "Alice");
        setId(user, 99L);
        user.setEncryptedRefreshToken("v1:iv:cipher");
    }

    @Test
    void decryptsRefreshTokenWithUserIdAadAndRefreshesIfExpired() throws Exception {
        ClientRegistration registration = googleRegistration();
        UserCredentials mockCredentials = mock(UserCredentials.class);

        when(tokenEncryptionService.decrypt("v1:iv:cipher", 99L)).thenReturn("raw-refresh-token");
        when(clientRegistrationRepository.findByRegistrationId("google")).thenReturn(registration);
        when(credentialsFactory.create("client-id", "client-secret", "raw-refresh-token")).thenReturn(mockCredentials);

        UserCredentials result = service.getRefreshedCredentials(user);

        assertThat(result).isSameAs(mockCredentials);
        verify(mockCredentials).refreshIfExpired();
    }

    @Test
    void missingRefreshTokenThrowsGoogleAuthException() {
        user.setEncryptedRefreshToken(null);

        assertThatThrownBy(() -> service.getRefreshedCredentials(user))
                .isInstanceOf(GoogleAuthException.class)
                .hasMessageContaining("No Google refresh token stored");
    }

    @Test
    void decryptionFailureTranslatesToGoogleAuthException() {
        when(tokenEncryptionService.decrypt("v1:iv:cipher", 99L))
                .thenThrow(new TokenEncryptionException("Bad tag"));

        assertThatThrownBy(() -> service.getRefreshedCredentials(user))
                .isInstanceOf(GoogleAuthException.class)
                .hasMessageContaining("could not be decrypted");
    }

    @Test
    void ioExceptionDuringRefreshThrowsGoogleAuthException() throws Exception {
        ClientRegistration registration = googleRegistration();
        UserCredentials mockCredentials = mock(UserCredentials.class);

        when(tokenEncryptionService.decrypt("v1:iv:cipher", 99L)).thenReturn("raw-refresh-token");
        when(clientRegistrationRepository.findByRegistrationId("google")).thenReturn(registration);
        when(credentialsFactory.create("client-id", "client-secret", "raw-refresh-token")).thenReturn(mockCredentials);
        doThrow(new IOException("400 invalid_grant")).when(mockCredentials).refreshIfExpired();

        assertThatThrownBy(() -> service.getRefreshedCredentials(user))
                .isInstanceOf(GoogleAuthException.class)
                .hasMessageContaining("Failed to refresh Google access token");
    }

    @Test
    void forceRefreshWrapsIoExceptionInGoogleAuthException() throws Exception {
        UserCredentials mockCredentials = mock(UserCredentials.class);
        doThrow(new IOException("Token revoked")).when(mockCredentials).refresh();

        assertThatThrownBy(() -> service.forceRefresh(mockCredentials, 99L))
                .isInstanceOf(GoogleAuthException.class)
                .hasMessageContaining("expired or was revoked");
    }

    private static ClientRegistration googleRegistration() {
        return ClientRegistration.withRegistrationId("google")
                .clientId("client-id")
                .clientSecret("client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .build();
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
