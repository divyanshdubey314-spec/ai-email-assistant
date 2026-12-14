-- V1__init_schema.sql
-- Initial schema for AI Email Assistant.
-- Note: We name the users table "app_users" instead of "users" because "user"/"users"
-- can conflict with SQL reserved keywords across PostgreSQL tooling and queries.

CREATE TABLE app_users (
    id                      BIGSERIAL PRIMARY KEY,
    email                   VARCHAR(320) NOT NULL UNIQUE,
    google_sub              VARCHAR(255) NOT NULL UNIQUE,
    display_name            VARCHAR(255),
    -- AES-256-GCM encrypted OAuth refresh token in format: "v1:<base64_iv>:<base64_ciphertext_and_tag>"
    encrypted_refresh_token TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE emails (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    -- Enforces idempotent email sync: re-syncing the same Gmail message never creates duplicates.
    gmail_message_id  VARCHAR(255) NOT NULL UNIQUE,
    gmail_thread_id   VARCHAR(255),
    sender            VARCHAR(512),
    subject           VARCHAR(1000),
    snippet           VARCHAR(1000),
    body_text         TEXT,
    received_at       TIMESTAMPTZ,
    priority          VARCHAR(20) NOT NULL DEFAULT 'LOW',
    category          VARCHAR(100),
    summary           TEXT,
    triage_status     VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    raw_triage_json   TEXT,
    synced_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_emails_user_received ON emails(user_id, received_at DESC);
CREATE INDEX idx_emails_user_priority ON emails(user_id, priority);
CREATE INDEX idx_emails_user_category ON emails(user_id, category);

CREATE TABLE action_items (
    id          BIGSERIAL PRIMARY KEY,
    email_id    BIGINT NOT NULL REFERENCES emails(id) ON DELETE CASCADE,
    title       VARCHAR(500) NOT NULL,
    due_date    DATE,
    type        VARCHAR(50) NOT NULL,
    completed   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_action_items_email_id ON action_items(email_id);

CREATE TABLE reply_drafts (
    id                  BIGSERIAL PRIMARY KEY,
    email_id            BIGINT NOT NULL REFERENCES emails(id) ON DELETE CASCADE,
    draft_body          TEXT NOT NULL,
    -- JSON array of proposed Calendar meeting slots shown alongside the reply draft.
    proposed_slots_json TEXT,
    status              VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL',
    gmail_draft_id      VARCHAR(255),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at         TIMESTAMPTZ
);

CREATE INDEX idx_reply_drafts_email_id ON reply_drafts(email_id);

CREATE TABLE calendar_proposals (
    id              BIGSERIAL PRIMARY KEY,
    email_id        BIGINT NOT NULL REFERENCES emails(id) ON DELETE CASCADE,
    title           VARCHAR(500) NOT NULL,
    start_time      TIMESTAMPTZ NOT NULL,
    end_time        TIMESTAMPTZ NOT NULL,
    attendee_email  VARCHAR(320),
    status          VARCHAR(30) NOT NULL DEFAULT 'PENDING_APPROVAL',
    google_event_id VARCHAR(255),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at     TIMESTAMPTZ
);

CREATE INDEX idx_calendar_proposals_email_id ON calendar_proposals(email_id);
