package com.example.aiemailassistant.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Synced Gmail message and its AI triage metadata.
 */
@Entity
@Table(name = "emails")
public class EmailMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(name = "gmail_message_id", nullable = false, unique = true, length = 255)
    private String gmailMessageId;

    @Column(name = "gmail_thread_id", length = 255)
    private String gmailThreadId;

    @Column(length = 512)
    private String sender;

    @Column(length = 1000)
    private String subject;

    @Column(length = 1000)
    private String snippet;

    @Column(name = "body_text", columnDefinition = "TEXT")
    private String bodyText;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority = Priority.LOW;

    @Column(length = 100)
    private String category;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "triage_status", nullable = false, length = 30)
    private TriageStatus triageStatus = TriageStatus.PENDING;

    @Column(name = "raw_triage_json", columnDefinition = "TEXT")
    private String rawTriageJson;

    @Column(name = "synced_at", nullable = false, updatable = false)
    private Instant syncedAt;

    @OneToMany(mappedBy = "email", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ActionItem> actionItems = new ArrayList<>();

    protected EmailMessage() {
        // Required by JPA
    }

    public EmailMessage(AppUser user, String gmailMessageId) {
        this.user = user;
        this.gmailMessageId = gmailMessageId;
    }

    @PrePersist
    void onCreate() {
        if (this.syncedAt == null) {
            this.syncedAt = Instant.now();
        }
    }

    public void addActionItem(ActionItem item) {
        item.setEmail(this);
        this.actionItems.add(item);
    }

    public void clearActionItems() {
        this.actionItems.forEach(item -> item.setEmail(null));
        this.actionItems.clear();
    }

    public Long getId() {
        return id;
    }

    public AppUser getUser() {
        return user;
    }

    public void setUser(AppUser user) {
        this.user = user;
    }

    public String getGmailMessageId() {
        return gmailMessageId;
    }

    public String getGmailThreadId() {
        return gmailThreadId;
    }

    public void setGmailThreadId(String gmailThreadId) {
        this.gmailThreadId = gmailThreadId;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getSnippet() {
        return snippet;
    }

    public void setSnippet(String snippet) {
        this.snippet = snippet;
    }

    public String getBodyText() {
        return bodyText;
    }

    public void setBodyText(String bodyText) {
        this.bodyText = bodyText;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(Instant receivedAt) {
        this.receivedAt = receivedAt;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public TriageStatus getTriageStatus() {
        return triageStatus;
    }

    public void setTriageStatus(TriageStatus triageStatus) {
        this.triageStatus = triageStatus;
    }

    public String getRawTriageJson() {
        return rawTriageJson;
    }

    public void setRawTriageJson(String rawTriageJson) {
        this.rawTriageJson = rawTriageJson;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }

    public List<ActionItem> getActionItems() {
        return actionItems;
    }

    @Override
    public String toString() {
        // Security invariant: never include full email bodyText or rawTriageJson in logs.
        return "EmailMessage{id=" + id
                + ", gmailMessageId='" + gmailMessageId + '\''
                + ", priority=" + priority
                + ", triageStatus=" + triageStatus
                + '}';
    }
}
