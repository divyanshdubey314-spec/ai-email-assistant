package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.ListMessagesResponse;
import com.google.api.services.gmail.model.Message;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.UserCredentials;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.List;

/**
 * Official Gmail Java API client implementation backed by {@link GoogleCredentialService}.
 *
 * <p>If Google rejects a request with HTTP 401 (e.g., an access token was revoked early),
 * this client forces a single refresh-token exchange and retries once before surfacing an error.
 */
@Service
public class GoogleGmailClient implements GmailClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleGmailClient.class);
    private static final String APPLICATION_NAME = "AI Email Assistant";
    private static final String USER_ME = "me";

    private final GoogleCredentialService credentialService;
    private final GmailFactory gmailFactory;

    @Autowired
    public GoogleGmailClient(GoogleCredentialService credentialService) {
        this(credentialService, credentials -> new Gmail.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                GsonFactory.getDefaultInstance(),
                new HttpCredentialsAdapter(credentials)
        ).setApplicationName(APPLICATION_NAME).build());
    }

    /**
     * Package-private constructor allowing unit tests to inject a mocked {@link GmailFactory}.
     */
    GoogleGmailClient(GoogleCredentialService credentialService, GmailFactory gmailFactory) {
        this.credentialService = credentialService;
        this.gmailFactory = gmailFactory;
    }

    @Override
    public List<String> listRecentInboxMessageIds(AppUser user, int maxResults) {
        return executeWithTokenRetry(user, gmail -> {
            ListMessagesResponse response = gmail.users().messages()
                    .list(USER_ME)
                    .setLabelIds(List.of("INBOX"))
                    .setMaxResults((long) maxResults)
                    .execute();

            if (response.getMessages() == null) {
                return Collections.emptyList();
            }
            return response.getMessages().stream()
                    .map(Message::getId)
                    .toList();
        }, "list inbox messages");
    }

    @Override
    public Message fetchMessage(AppUser user, String gmailMessageId) {
        return executeWithTokenRetry(user, gmail ->
                gmail.users().messages()
                        .get(USER_ME, gmailMessageId)
                        .setFormat("full")
                        .execute(),
                "fetch message id=" + gmailMessageId
        );
    }

    private <T> T executeWithTokenRetry(AppUser user, GmailCall<T> call, String operationDesc) {
        UserCredentials credentials = credentialService.getRefreshedCredentials(user);
        try {
            Gmail gmail = gmailFactory.create(credentials);
            return call.execute(gmail);
        } catch (GoogleJsonResponseException ex) {
            if (ex.getStatusCode() == 401) {
                log.info("Received 401 from Gmail API during [{}] for userId={}; forcing token refresh and retrying once",
                        operationDesc, user.getId());
                UserCredentials refreshed = credentialService.forceRefresh(credentials, user.getId());
                try {
                    Gmail retryGmail = gmailFactory.create(refreshed);
                    return call.execute(retryGmail);
                } catch (IOException | GeneralSecurityException retryEx) {
                    throw new GmailSyncException("Gmail API failed after token refresh during " + operationDesc, retryEx);
                }
            }
            log.warn("Gmail API HTTP {} during [{}] for userId={}", ex.getStatusCode(), operationDesc, user.getId());
            throw new GmailSyncException("Gmail API returned HTTP " + ex.getStatusCode() + " during " + operationDesc, ex);
        } catch (IOException | GeneralSecurityException ex) {
            log.warn("Gmail API error during [{}] for userId={}: {}", operationDesc, user.getId(), ex.getMessage());
            throw new GmailSyncException("Failed to communicate with Gmail API during " + operationDesc, ex);
        }
    }

    @FunctionalInterface
    interface GmailFactory {
        Gmail create(UserCredentials credentials) throws GeneralSecurityException, IOException;
    }

    @FunctionalInterface
    private interface GmailCall<T> {
        T execute(Gmail gmail) throws IOException;
    }
}
