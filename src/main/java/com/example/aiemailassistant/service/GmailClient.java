package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.google.api.services.gmail.model.Message;

import java.util.List;

/**
 * Abstraction over Gmail API calls so {@link GmailSyncService} can be unit-tested
 * with Mockito without making live HTTP calls to Google.
 */
public interface GmailClient {

    /**
     * Lists up to {@code maxResults} recent message IDs from the user's Gmail inbox.
     */
    List<String> listRecentInboxMessageIds(AppUser user, int maxResults);

    /**
     * Fetches the full Gmail message payload for the given {@code gmailMessageId}.
     */
    Message fetchMessage(AppUser user, String gmailMessageId);
}
