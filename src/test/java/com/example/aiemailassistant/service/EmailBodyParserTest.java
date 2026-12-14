package com.example.aiemailassistant.service;

import com.google.api.services.gmail.model.Message;
import com.google.api.services.gmail.model.MessagePart;
import com.google.api.services.gmail.model.MessagePartBody;
import com.google.api.services.gmail.model.MessagePartHeader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EmailBodyParserTest {

    private EmailBodyParser parser;

    @BeforeEach
    void setUp() {
        parser = new EmailBodyParser();
    }

    @Test
    void prefersPlainTextAndStripsQuotedGmailReplies() {
        String plain = """
                Hi team,
                Let's meet tomorrow at 2pm.

                On Mon, Dec 14, 2026 at 10:00 AM Bob <bob@example.com> wrote:
                > Sounds good, when are you free?
                > Best, Bob
                """;

        Message message = new Message()
                .setId("msg-1")
                .setThreadId("thread-1")
                .setSnippet("Hi team...")
                .setPayload(new MessagePart()
                        .setMimeType("multipart/alternative")
                        .setHeaders(List.of(
                                new MessagePartHeader().setName("From").setValue("Alice <alice@example.com>"),
                                new MessagePartHeader().setName("Subject").setValue("Sync meeting"),
                                new MessagePartHeader().setName("Date").setValue("Mon, 14 Dec 2026 10:15:00 +0000")
                        ))
                        .setParts(List.of(
                                part("text/plain", plain),
                                part("text/html", "<p>HTML fallback should not be used</p>")
                        )));

        EmailBodyParser.ParsedEmail parsed = parser.parse(message);

        assertThat(parsed.gmailMessageId()).isEqualTo("msg-1");
        assertThat(parsed.sender()).isEqualTo("Alice <alice@example.com>");
        assertThat(parsed.subject()).isEqualTo("Sync meeting");
        assertThat(parsed.receivedAt()).isEqualTo(Instant.parse("2026-12-14T10:15:00Z"));
        assertThat(parsed.bodyText()).isEqualTo("Hi team,\nLet's meet tomorrow at 2pm.");
    }

    @Test
    void convertsHtmlWithJsoupAndRemovesQuotedBlocksWhenPlainTextAbsent() {
        String html = """
                <html>
                  <head><style>.x { color: red; }</style></head>
                  <body>
                    <div>Hello Alice,<br>Please review the Q4 slides.</div>
                    <p>Thanks!<br>Bob</p>
                    <div class="gmail_quote">
                      <div class="gmail_attr">On Sun, Dec 13, 2026 Alice wrote:</div>
                      <blockquote>Old quoted text that should be removed</blockquote>
                    </div>
                  </body>
                </html>
                """;

        Message message = new Message()
                .setId("msg-2")
                .setInternalDate(1765707300000L)
                .setPayload(new MessagePart()
                        .setMimeType("text/html")
                        .setHeaders(List.of(
                                new MessagePartHeader().setName("From").setValue("bob@example.com"),
                                new MessagePartHeader().setName("Subject").setValue("Q4 Slides")
                        ))
                        .setBody(new MessagePartBody().setData(encodeUrl(html))));

        EmailBodyParser.ParsedEmail parsed = parser.parse(message);

        assertThat(parsed.receivedAt()).isEqualTo(Instant.ofEpochMilli(1765707300000L));
        assertThat(parsed.bodyText())
                .contains("Hello Alice,")
                .contains("Please review the Q4 slides.")
                .contains("Thanks!")
                .doesNotContain("color: red")
                .doesNotContain("Old quoted text");
    }

    @Test
    void stripsOutlookStyleReplyHeaderBlocks() {
        String text = """
                Confirmed for Friday at 11am.

                From: Bob <bob@example.com>
                Sent: Monday, December 14, 2026 9:00 AM
                To: Alice <alice@example.com>
                Subject: RE: Friday catchup

                Are you free Friday?
                """;

        assertThat(parser.stripQuotedReplies(text)).isEqualTo("Confirmed for Friday at 11am.");
    }

    private static MessagePart part(String mimeType, String content) {
        return new MessagePart()
                .setMimeType(mimeType)
                .setBody(new MessagePartBody().setData(encodeUrl(content)));
    }

    private static String encodeUrl(String content) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(content.getBytes(StandardCharsets.UTF_8));
    }
}
