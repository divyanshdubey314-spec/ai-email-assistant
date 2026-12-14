package com.example.aiemailassistant.service;

import com.example.aiemailassistant.config.SyncProperties;
import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.domain.EmailMessage;
import com.example.aiemailassistant.repository.EmailMessageRepository;
import com.google.api.services.gmail.model.Message;
import com.google.api.services.gmail.model.MessagePart;
import com.google.api.services.gmail.model.MessagePartBody;
import com.google.api.services.gmail.model.MessagePartHeader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GmailSyncServiceTest {

    @Mock
    private GmailClient gmailClient;

    @Mock
    private EmailMessageRepository emailMessageRepository;

    private GmailSyncService syncService;
    private AppUser user;

    @BeforeEach
    void setUp() {
        syncService = new GmailSyncService(
                gmailClient,
                new EmailBodyParser(),
                emailMessageRepository,
                new SyncProperties(20)
        );
        user = new AppUser("alice@example.com", "sub-1", "Alice");
        setId(user, 1L);
    }

    @Test
    void syncsNewEmailsAndSkipsAlreadyStoredDuplicatesWithoutFetchingThem() {
        when(gmailClient.listRecentInboxMessageIds(user, 20)).thenReturn(List.of("msg-new", "msg-existing"));
        when(emailMessageRepository.existsByGmailMessageId("msg-new")).thenReturn(false);
        when(emailMessageRepository.existsByGmailMessageId("msg-existing")).thenReturn(true);
        when(gmailClient.fetchMessage(user, "msg-new")).thenReturn(sampleMessage("msg-new", "Hello"));
        when(emailMessageRepository.save(any(EmailMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        GmailSyncService.SyncResult result = syncService.syncRecentEmails(user);

        assertThat(result).isEqualTo(new GmailSyncService.SyncResult(2, 1, 1));
        verify(gmailClient, never()).fetchMessage(user, "msg-existing");

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailMessageRepository).save(captor.capture());
        assertThat(captor.getValue().getGmailMessageId()).isEqualTo("msg-new");
        assertThat(captor.getValue().getBodyText()).isEqualTo("Body content");
    }

    @Test
    void handlesConcurrentDuplicateInsertGracefully() {
        when(gmailClient.listRecentInboxMessageIds(user, 20)).thenReturn(List.of("msg-race"));
        when(emailMessageRepository.existsByGmailMessageId("msg-race")).thenReturn(false);
        when(gmailClient.fetchMessage(user, "msg-race")).thenReturn(sampleMessage("msg-race", "Race"));
        when(emailMessageRepository.save(any(EmailMessage.class)))
                .thenThrow(new DataIntegrityViolationException("unique violation"));

        GmailSyncService.SyncResult result = syncService.syncRecentEmails(user);

        assertThat(result).isEqualTo(new GmailSyncService.SyncResult(1, 0, 1));
    }

    private static Message sampleMessage(String id, String subject) {
        String encodedBody = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("Body content".getBytes(StandardCharsets.UTF_8));
        return new Message()
                .setId(id)
                .setThreadId("thread-" + id)
                .setSnippet("Body content")
                .setInternalDate(1765707300000L)
                .setPayload(new MessagePart()
                        .setMimeType("text/plain")
                        .setHeaders(List.of(
                                new MessagePartHeader().setName("From").setValue("bob@example.com"),
                                new MessagePartHeader().setName("Subject").setValue(subject)
                        ))
                        .setBody(new MessagePartBody().setData(encodedBody)));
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
