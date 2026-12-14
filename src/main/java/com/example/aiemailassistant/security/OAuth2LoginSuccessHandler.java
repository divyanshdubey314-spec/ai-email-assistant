package com.example.aiemailassistant.security;

import com.example.aiemailassistant.service.UserOAuthService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Persists the authenticated Google user and encrypts any issued refresh token
 * before redirecting to {@code /inbox}.
 */
@Component
public class OAuth2LoginSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final OAuth2AuthorizedClientService authorizedClientService;
    private final UserOAuthService userOAuthService;

    public OAuth2LoginSuccessHandler(
            OAuth2AuthorizedClientService authorizedClientService,
            UserOAuthService userOAuthService
    ) {
        this.authorizedClientService = authorizedClientService;
        this.userOAuthService = userOAuthService;
        setDefaultTargetUrl("/inbox");
        setAlwaysUseDefaultTargetUrl(true);
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException, ServletException {
        if (authentication instanceof OAuth2AuthenticationToken oauthToken) {
            OAuth2User principal = oauthToken.getPrincipal();
            String googleSub = principal.getAttribute("sub");
            String email = principal.getAttribute("email");
            String displayName = principal.getAttribute("name");

            OAuth2AuthorizedClient authorizedClient = authorizedClientService.loadAuthorizedClient(
                    oauthToken.getAuthorizedClientRegistrationId(),
                    oauthToken.getName()
            );

            String refreshTokenValue = null;
            if (authorizedClient != null) {
                OAuth2RefreshToken refreshToken = authorizedClient.getRefreshToken();
                if (refreshToken != null) {
                    refreshTokenValue = refreshToken.getTokenValue();
                }
            }

            userOAuthService.upsertGoogleUser(googleSub, email, displayName, refreshTokenValue);
        }

        super.onAuthenticationSuccess(request, response, authentication);
    }
}
