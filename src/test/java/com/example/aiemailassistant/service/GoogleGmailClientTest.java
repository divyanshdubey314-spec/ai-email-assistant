package com.example.aiemailassistant.service;

import com.example.aiemailassistant.domain.AppUser;
import com.google.api.client.googleapis.json.GoogleJsonError;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.ListMessagesResponse;
import com.google.api.services.gmail.model.Message;
import com.google.auth.oauth2.UserCredentials;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleGmailClientTest {

    @Mock
    private GoogleCredentialService credentialService;

    @Mock
    private GoogleGmailClient.GmailFactory gmailFactory;

    private GoogleGmailClient client;
    private AppUser user;

    @BeforeEach
    void setUp() {
        client = new GoogleGmailClient(credentialService, gmailFactory);
        user = new AppUser("alice@example.com", "sub-1", "Alice");
        setId(user, 10L);
    }

    @Test
    void listsRecentInboxMessageIds() throws Exception {
        UserCredentials creds = mock(UserCredentials.class);
        Gmail gmail = mock(Gmail.class);
        Gmail.Users users = mock(Gmail.Users.class);
        Gmail.Users.Messages messages = mock(Gmail.Users.Messages.class);
        Gmail.Users.Messages.List listReq = mock(Gmail.Users.Messages.List.class);

        when(credentialService.getRefreshedCredentials(user)).thenReturn(creds);
        when(gmailFactory.create(creds)).thenReturn(gmail);
        when(gmail.users()).thenReturn(users);
        when(users.messages()).thenReturn(messages);
        when(messages.list("me")).thenReturn(listReq);
        when(listReq.setLabelIds(List.of("INBOX"))).thenReturn(listReq);
        when(listReq.setMaxResults(20L)).thenReturn(listReq);
        when(listReq.execute()).thenReturn(new ListMessagesResponse()
                .setMessages(List.of(new Message().setId("m1"), new Message().setId("m2"))));

        List<String> ids = client.listRecentInboxMessageIds(user, 20);

        assertThat(ids).containsExactly("m1", "m2");
    }

    @Test
    void retriesOnceAfterForceRefreshOnHttp401() throws Exception {
        UserCredentials initialCreds = mock(UserCredentials.class);
        UserCredentials refreshedCreds = mock(UserCredentials.class);
        Gmail gmail1 = mock(Gmail.class);
        Gmail gmail2 = mock(Gmail.class);

        Gmail.Users users1 = mock(Gmail.Users.class);
        Gmail.Users.Messages messages1 = mock(Gmail.Users.Messages.class);
        Gmail.Users.Messages.Get getReq1 = mock(Gmail.Users.Messages.Get.class);

        Gmail.Users users2 = mock(Gmail.Users.class);
        Gmail.Users.Messages messages2 = mock(Gmail.Users.Messages.class);
        Gmail.Users.Messages.Get getReq2 = mock(Gmail.Users.Messages.Get.class);

        when(credentialService.getRefreshedCredentials(user)).thenReturn(initialCreds);
        when(gmailFactory.create(initialCreds)).thenReturn(gmail1);
        when(gmail1.users()).thenReturn(users1);
        when(users1.messages()).thenReturn(messages1);
        when(messages1.get("me", "m1")).thenReturn(getReq1);
        when(getReq1.setFormat("full")).thenReturn(getReq1);
        when(getReq1.execute()).thenThrow(googleJsonException(401));

        when(credentialService.forceRefresh(initialCreds, 10L)).thenReturn(refreshedCreds);
        when(gmailFactory.create(refreshedCreds)).thenReturn(gmail2);
        when(gmail2.users()).thenReturn(users2);
        when(users2.messages()).thenReturn(messages2);
        when(messages2.get("me", "m1")).thenReturn(getReq2);
        when(getReq2.setFormat("full")).thenReturn(getReq2);
        Message expected = new Message().setId("m1");
        when(getReq2.execute()).thenReturn(expected);

        Message result = client.fetchMessage(user, "m1");

        assertThat(result).isSameAs(expected);
        verify(credentialService).forceRefresh(initialCreds, 10L);
    }

    @Test
    void throwsGmailSyncExceptionOnNon401ApiErrorOrIoFailure() throws Exception {
        UserCredentials creds = mock(UserCredentials.class);
        Gmail gmail = mock(Gmail.class);
        Gmail.Users users = mock(Gmail.Users.class);
        Gmail.Users.Messages messages = mock(Gmail.Users.Messages.class);
        Gmail.Users.Messages.List listReq = mock(Gmail.Users.Messages.List.class);

        when(credentialService.getRefreshedCredentials(user)).thenReturn(creds);
        when(gmailFactory.create(creds)).thenReturn(gmail);
        when(gmail.users()).thenReturn(users);
        when(users.messages()).thenReturn(messages);
        when(messages.list("me")).thenReturn(listReq);
        when(listReq.setLabelIds(List.of("INBOX"))).thenReturn(listReq);
        when(listReq.setMaxResults(20L)).thenReturn(listReq);
        when(listReq.execute()).thenThrow(new IOException("Connection reset"));

        assertThatThrownBy(() -> client.listRecentInboxMessageIds(user, 20))
                .isInstanceOf(GmailSyncException.class);
    }

    private static GoogleJsonResponseException googleJsonException(int statusCode) {
        GoogleJsonError error = new GoogleJsonError();
        error.setCode(statusCode);
        HttpResponseException.Builder builder =
                new HttpResponseException.Builder(statusCode, "Unauthorized", new HttpHeaders());
        return new GoogleJsonResponseException(builder, error);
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
