package com.example.aiemailassistant.controller;

import com.example.aiemailassistant.config.SyncProperties;
import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.domain.EmailMessage;
import com.example.aiemailassistant.service.GmailSyncException;
import com.example.aiemailassistant.service.GmailSyncService;
import com.example.aiemailassistant.service.GoogleAuthException;
import com.example.aiemailassistant.service.UserOAuthService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Serves the {@code /inbox} view and triggers manual Gmail synchronization.
 */
@Controller
public class InboxController {

    private final UserOAuthService userOAuthService;
    private final GmailSyncService gmailSyncService;
    private final SyncProperties syncProperties;

    public InboxController(
            UserOAuthService userOAuthService,
            GmailSyncService gmailSyncService,
            SyncProperties syncProperties
    ) {
        this.userOAuthService = userOAuthService;
        this.gmailSyncService = gmailSyncService;
        this.syncProperties = syncProperties;
    }

    @GetMapping("/inbox")
    public String inbox(@AuthenticationPrincipal OAuth2User principal, Model model) {
        AppUser user = userOAuthService.getRequiredUser(principal);
        List<EmailMessage> emails = gmailSyncService.getInboxEmails(user);

        model.addAttribute("userEmail", user.getEmail());
        model.addAttribute("displayName", user.getDisplayName());
        model.addAttribute("emails", emails);
        model.addAttribute("maxEmails", syncProperties.maxEmails());
        model.addAttribute("hasRefreshToken",
                user.getEncryptedRefreshToken() != null && !user.getEncryptedRefreshToken().isBlank());
        return "inbox";
    }

    @PostMapping("/inbox/sync")
    public String syncInbox(
            @AuthenticationPrincipal OAuth2User principal,
            RedirectAttributes redirectAttributes
    ) {
        try {
            AppUser user = userOAuthService.getRequiredUser(principal);
            GmailSyncService.SyncResult result = gmailSyncService.syncRecentEmails(user);
            redirectAttributes.addFlashAttribute(
                    "syncSuccess",
                    String.format("Synced %d new email(s) (%d already up to date, %d fetched).",
                            result.newlySaved(), result.skippedDuplicates(), result.fetched())
            );
        } catch (GoogleAuthException | GmailSyncException ex) {
            redirectAttributes.addFlashAttribute("syncError", ex.getMessage());
        }
        return "redirect:/inbox";
    }
}
