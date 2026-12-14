package com.example.aiemailassistant.domain;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * AI-generated reply suggestion awaiting explicit human approval before creating a Gmail draft.
 */
@Entity
@Table(name = "reply_drafts")
public class ReplyDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "email_id", nullable = false)
    private EmailMessage email;

    @Column(name = "draft_body", nullable = false, columnDefinition = "TEXT")
    private String draftBody;

    @Column(name = "proposed_slots_json", columnDefinition = "TEXT")
    private String proposedSlotsJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProposalStatus status = ProposalStatus.PENDING_APPROVAL;

    @Column(name = "gmail_draft_id", length = 255)
    private String gmailDraftId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "approved_at")
    private Instant approvedAt;

    protected ReplyDraft() {
        // Required by JPA
    }

    public ReplyDraft(EmailMessage email, String draftBody, String proposedSlotsJson) {
        this.email = email;
        this.draftBody = draftBody;
        this.proposedSlotsJson = proposedSlotsJson;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public EmailMessage getEmail() {
        return email;
    }

    public String getDraftBody() {
        return draftBody;
    }

    public void setDraftBody(String draftBody) {
        this.draftBody = draftBody;
    }

    public String getProposedSlotsJson() {
        return proposedSlotsJson;
    }

    public void setProposedSlotsJson(String proposedSlotsJson) {
        this.proposedSlotsJson = proposedSlotsJson;
    }

    public ProposalStatus getStatus() {
        return status;
    }

    public void setStatus(ProposalStatus status) {
        this.status = status;
    }

    public String getGmailDraftId() {
        return gmailDraftId;
    }

    public void setGmailDraftId(String gmailDraftId) {
        this.gmailDraftId = gmailDraftId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(Instant approvedAt) {
        this.approvedAt = approvedAt;
    }

    @Override
    public String toString() {
        return "ReplyDraft{id=" + id + ", status=" + status + ", gmailDraftId='" + gmailDraftId + "'}";
    }
}
