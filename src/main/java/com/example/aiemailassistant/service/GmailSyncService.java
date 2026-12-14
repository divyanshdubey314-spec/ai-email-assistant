package com.example.aiemailassistant.service;

import com.example.aiemailassistant.config.SyncProperties;
import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.domain.EmailMessage;
import com.example.aiemailassistant.repository.EmailMessageRepository;
import com.google.api.services.gmail.model.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Synchronizes recent Gmail inbox messages into PostgreSQL without creating duplicates.
 *
 * <p>Deduplication works in two layers:
 * <ol>
 *   <li>A fast pre-check via {@link EmailMessageRepository#existsByGmailMessageId(String)}
 *       so already-synced emails don't even require a {@code messages.get} Gmail API call.</li>
 *   <li>A database {@code UNIQUE} constraint on {@code emails.gmail_message_id} caught via
 *       {@link DataIntegrityViolationException} if two sync requests race concurrently.</li>
 * </ol>
 */
@Service
public class GmailSyncService {

    private static final Logger log = LoggerFactory.getLogger(GmailSyncService.class);

    private final GmailClient gmailClient;
    private final EmailBodyParser bodyParser;
    private final EmailMessageRepository emailMessageRepository;
    private final SyncProperties syncProperties;

    public GmailSyncService(
            GmailClient gmailClient,
            EmailBodyParser bodyParser,
            EmailMessageRepository emailMessageRepository,
            SyncProperties syncProperties
    ) {
        this.gmailClient = gmailClient;
        this.bodyParser = bodyParser;
        this.emailMessageRepository = emailMessageRepository;
        this.syncProperties = syncProperties;
    }

    public SyncResult syncRecentEmails(AppUser user) {
        if (user == null || user.getId() == null) {
            throw new IllegalArgumentException("User must be persisted before syncing emails");
        }

        List<String> messageIds = gmailClient.listRecentInboxMessageIds(user, syncProperties.maxEmails());
        int savedCount = 0;
        int skippedCount = 0;

        for (String messageId : messageIds) {
            if (emailMessageRepository.existsByGmailMessageId(messageId)) {
                skippedCount++;
                continue;
            }

            Message rawMessage = gmailClient.fetchMessage(user, messageId);
            EmailBodyParser.ParsedEmail parsed = bodyParser.parse(rawMessage);

            EmailMessage entity = new EmailMessage(user, parsed.gmailMessageId());
            entity.setGmailThreadId(parsed.threadId());
            entity.setSender(truncate(parsed.sender(), 512));
            entity.setSubject(truncate(parsed.subject(), 1000));
            entity.setSnippet(truncate(parsed.snippet(), 1000));
            entity.setBodyText(parsed.bodyText());
            entity.setReceivedAt(parsed.receivedAt());

            try {
                emailMessageRepository.save(entity);
                savedCount++;
            } catch (DataIntegrityViolationException duplicateRace) {
                // Concurrent sync already inserted this gmail_message_id; skip safely.
                skippedCount++;
            }
        }

        // Security invariant: log only counts and userId, never email bodies or subjects.
        log.info("Gmail sync completed for userId={}: fetched={}, saved={}, skippedDuplicates={}",
                user.getId(), messageIds.size(), savedCount, skippedCount);

        return new SyncResult(messageIds.size(), savedCount, skippedCount);
    }

    public List<EmailMessage> getInboxEmails(AppUser user) {
        if (user == null || user.getId() == null) {
            throw new IllegalArgumentException("User must be persisted");
        }
        return emailMessageRepository.findByUserIdOrderByReceivedAtDesc(user.getId());
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }

    public record SyncResult(int fetched, int newlySaved, int skippedDuplicates) {
    }
}
