package com.example.aiemailassistant.domain;

/**
 * Approval state for AI-suggested Gmail drafts and Google Calendar events.
 * Nothing is ever persisted to Gmail or Google Calendar until explicitly {@link #APPROVED}.
 */
public enum ProposalStatus {
    PENDING_APPROVAL,
    APPROVED,
    REJECTED
}
