package com.example.aiemailassistant.service;

import com.google.api.services.gmail.model.Message;
import com.google.api.services.gmail.model.MessagePart;
import com.google.api.services.gmail.model.MessagePartHeader;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Extracts normalized metadata and clean plain-text bodies from Gmail {@link Message} payloads.
 *
 * <p>Prefers {@code text/plain} MIME parts, falls back to {@code text/html} rendered via Jsoup,
 * and strips common quoted-reply chains so downstream storage and LLM prompts focus on the new message.
 * Never logs raw email content.
 */
@Service
public class EmailBodyParser {

    private static final String NEWLINE_MARKER = " \u0000NL\u0000 ";
    private static final Pattern GMAIL_ATTRIBUTION_SINGLE = Pattern.compile("^On\\s+.+wrote:\\s*$");
    private static final Pattern GMAIL_ATTRIBUTION_START = Pattern.compile("^On\\s+.+$");
    private static final Pattern GMAIL_ATTRIBUTION_END = Pattern.compile(".*wrote:\\s*$");
    private static final Pattern OUTLOOK_DIVIDER = Pattern.compile("^_{10,}\\s*$");
    private static final Pattern ORIGINAL_MESSAGE = Pattern.compile("^-{2,}\\s*Original Message\\s*-{2,}\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTI_BLANK_LINES = Pattern.compile("\\n{3,}");

    public ParsedEmail parse(Message message) {
        if (message == null) {
            throw new IllegalArgumentException("Gmail message must not be null");
        }

        MessagePart payload = message.getPayload();
        List<MessagePartHeader> headers = payload != null && payload.getHeaders() != null
                ? payload.getHeaders()
                : List.of();

        String sender = findHeader(headers, "From");
        String subject = findHeader(headers, "Subject");
        String dateHeader = findHeader(headers, "Date");
        Instant receivedAt = parseReceivedAt(dateHeader, message.getInternalDate());

        BodyCandidates candidates = new BodyCandidates();
        if (payload != null) {
            collectBodyParts(payload, candidates);
        }

        String rawText;
        if (candidates.plainText != null && !candidates.plainText.isBlank()) {
            rawText = candidates.plainText;
        } else if (candidates.htmlText != null && !candidates.htmlText.isBlank()) {
            rawText = htmlToPlainText(candidates.htmlText);
        } else if (message.getSnippet() != null) {
            rawText = message.getSnippet();
        } else {
            rawText = "";
        }

        String cleanedBody = stripQuotedReplies(rawText);

        return new ParsedEmail(
                message.getId(),
                message.getThreadId(),
                sender,
                subject,
                receivedAt,
                message.getSnippet(),
                cleanedBody
        );
    }

    String htmlToPlainText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }

        Document doc = Jsoup.parse(html);
        // Remove hidden/non-content elements and common quoted-reply containers before text extraction.
        doc.select("script, style, head, .gmail_quote, .gmail_attr, blockquote, #divRplyFwdMsg").remove();
        // Preserve visual line breaks across Jsoup's whitespace-normalizing text() call.
        doc.select("br").after(NEWLINE_MARKER);
        doc.select("p, div, li, tr, h1, h2, h3, h4, h5, h6").before(NEWLINE_MARKER);

        String extracted = doc.text().replace(NEWLINE_MARKER.trim(), "\n");
        // Clean up spaces adjacent to inserted newlines
        String[] lines = extracted.split("\n", -1);
        List<String> trimmedLines = new ArrayList<>(lines.length);
        for (String line : lines) {
            trimmedLines.add(line.trim());
        }
        return MULTI_BLANK_LINES.matcher(String.join("\n", trimmedLines)).replaceAll("\n\n").trim();
    }

    String stripQuotedReplies(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<String> kept = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();

            if (ORIGINAL_MESSAGE.matcher(trimmed).matches() || OUTLOOK_DIVIDER.matcher(trimmed).matches()) {
                break;
            }
            if (GMAIL_ATTRIBUTION_SINGLE.matcher(trimmed).matches()) {
                break;
            }
            // Handle 2-line wrapped Gmail attribution: "On Mon, ... at 10:00 AM\nAlice <a@b.com> wrote:"
            if (i + 1 < lines.length
                    && GMAIL_ATTRIBUTION_START.matcher(trimmed).matches()
                    && GMAIL_ATTRIBUTION_END.matcher(lines[i + 1].trim()).matches()) {
                break;
            }
            // Handle Outlook-style "From: ...\nSent: ..." header blocks
            if (trimmed.startsWith("From:") && isFollowedByEmailHeader(lines, i + 1)) {
                break;
            }
            // Drop individual ">" quoted lines if any appear inline
            if (trimmed.startsWith(">")) {
                continue;
            }

            kept.add(line);
        }

        String result = String.join("\n", kept);
        return MULTI_BLANK_LINES.matcher(result).replaceAll("\n\n").trim();
    }

    private static boolean isFollowedByEmailHeader(String[] lines, int startIndex) {
        int limit = Math.min(lines.length, startIndex + 3);
        for (int j = startIndex; j < limit; j++) {
            String next = lines[j].trim();
            if (next.startsWith("Sent:") || next.startsWith("Date:") || next.startsWith("To:")) {
                return true;
            }
        }
        return false;
    }

    private static void collectBodyParts(MessagePart part, BodyCandidates candidates) {
        String mimeType = part.getMimeType() != null ? part.getMimeType().toLowerCase(Locale.ROOT) : "";

        if ("text/plain".equals(mimeType) && candidates.plainText == null) {
            String decoded = decodeBase64Data(part);
            if (!decoded.isBlank()) {
                candidates.plainText = decoded;
            }
        } else if ("text/html".equals(mimeType) && candidates.htmlText == null) {
            String decoded = decodeBase64Data(part);
            if (!decoded.isBlank()) {
                candidates.htmlText = decoded;
            }
        }

        if (part.getParts() != null) {
            for (MessagePart child : part.getParts()) {
                collectBodyParts(child, candidates);
            }
        }
    }

    private static String decodeBase64Data(MessagePart part) {
        if (part.getBody() == null || part.getBody().getData() == null) {
            return "";
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(part.getBody().getData());
            return new String(decoded, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    private static String findHeader(List<MessagePartHeader> headers, String targetName) {
        for (MessagePartHeader header : headers) {
            if (header.getName() != null && header.getName().equalsIgnoreCase(targetName)) {
                return header.getValue();
            }
        }
        return null;
    }

    private static Instant parseReceivedAt(String dateHeader, Long internalDateMillis) {
        if (dateHeader != null && !dateHeader.isBlank()) {
            // Strip optional trailing timezone comment such as " (UTC)" or " (PST)"
            String sanitized = dateHeader.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
            try {
                return ZonedDateTime.parse(sanitized, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            } catch (DateTimeParseException ignored) {
                // Fall back to Gmail's internalDate timestamp below
            }
        }
        if (internalDateMillis != null && internalDateMillis > 0) {
            return Instant.ofEpochMilli(internalDateMillis);
        }
        return Instant.now();
    }

    private static final class BodyCandidates {
        String plainText;
        String htmlText;
    }

    public record ParsedEmail(
            String gmailMessageId,
            String threadId,
            String sender,
            String subject,
            Instant receivedAt,
            String snippet,
            String bodyText
    ) {
    }
}
