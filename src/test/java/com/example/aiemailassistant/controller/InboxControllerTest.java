package com.example.aiemailassistant.controller;

import com.example.aiemailassistant.config.SecurityConfig;
import com.example.aiemailassistant.config.SyncProperties;
import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.domain.EmailMessage;
import com.example.aiemailassistant.security.OAuth2LoginSuccessHandler;
import com.example.aiemailassistant.service.GmailSyncException;
import com.example.aiemailassistant.service.GmailSyncService;
import com.example.aiemailassistant.service.UserOAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(InboxController.class)
@Import(SecurityConfig.class)
@EnableConfigurationProperties(SyncProperties.class)
class InboxControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;

    @MockBean
    private UserOAuthService userOAuthService;

    @MockBean
    private GmailSyncService gmailSyncService;

    @Test
    void unauthenticatedInboxRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/inbox"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void authenticatedUserSeesSyncedEmailsInInbox() throws Exception {
        AppUser user = new AppUser("alice@example.com", "sub-1", "Alice");
        user.setEncryptedRefreshToken("v1:iv:cipher");

        EmailMessage msg = new EmailMessage(user, "msg-1");
        msg.setSender("bob@example.com");
        msg.setSubject("Weekly sync");
        msg.setBodyText("Can we meet Thursday?");
        msg.setReceivedAt(Instant.now());

        when(userOAuthService.getRequiredUser(any())).thenReturn(user);
        when(gmailSyncService.getInboxEmails(user)).thenReturn(List.of(msg));

        mockMvc.perform(get("/inbox").with(oauth2Login().attributes(attrs -> {
                    attrs.put("sub", "sub-1");
                    attrs.put("email", "alice@example.com");
                })))
                .andExpect(status().isOk())
                .andExpect(view().name("inbox"))
                .andExpect(model().attributeExists("emails", "userEmail", "maxEmails"))
                .andExpect(model().attribute("hasRefreshToken", true));
    }

    @Test
    void postSyncRedirectsWithFlashSummaryOnSuccess() throws Exception {
        AppUser user = new AppUser("alice@example.com", "sub-1", "Alice");
        when(userOAuthService.getRequiredUser(any())).thenReturn(user);
        when(gmailSyncService.syncRecentEmails(user))
                .thenReturn(new GmailSyncService.SyncResult(20, 5, 15));

        mockMvc.perform(post("/inbox/sync")
                        .with(oauth2Login())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inbox"))
                .andExpect(flash().attributeExists("syncSuccess"));
    }

    @Test
    void postSyncRedirectsWithFlashErrorWhenGmailFails() throws Exception {
        AppUser user = new AppUser("alice@example.com", "sub-1", "Alice");
        when(userOAuthService.getRequiredUser(any())).thenReturn(user);
        when(gmailSyncService.syncRecentEmails(user))
                .thenThrow(new GmailSyncException("Gmail API returned HTTP 429"));

        mockMvc.perform(post("/inbox/sync")
                        .with(oauth2Login())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inbox"))
                .andExpect(flash().attribute("syncError", "Gmail API returned HTTP 429"));
    }
}
