# AI Email Assistant (Gmail + Google Calendar)

A Spring Boot 3 / Java 17 web application that connects to Gmail and Google Calendar via OAuth2, triages incoming emails using a pluggable LLM client (`LlmClient`), extracts structured action items, and proposes reply drafts with free/busy meeting slots. **All external actions (creating Gmail drafts or Calendar events) require explicit human approval.**

---

## Phased Build Plan

- **Phase 1 (Complete):** Project skeleton, Docker Compose PostgreSQL, Flyway migrations, JPA domain model, AES-256-GCM + AAD refresh-token encryption at rest, unit & Testcontainers DB tests.
- **Phase 2 (Current):** Google OAuth2 login (minimum scopes, `access_type=offline`, `prompt=consent`), encrypted refresh-token persistence & refresh handling, Jsoup HTML-to-text & quoted-reply stripping, deduplicated Gmail sync (`gmail_message_id`), `/inbox` UI & Sync button.
- **Phase 3 (Next):** `LlmClient` abstraction, prompt-injection isolation for untrusted email content, JSON Schema validation, retry-once + `priority=low` fallback.
- **Phase 4:** Google Calendar Free/Busy slot suggestion, human-approved Gmail draft & Calendar event creation, Thymeleaf inbox/detail/side-panel UI with filters.

---

## Architecture & Key Design Decisions (Interview Notes)

1. **Flyway + `ddl-auto: validate`:**
   Flyway (`src/main/resources/db/migration/V1__init_schema.sql`) is the single source of truth for database schema changes. Setting `spring.jpa.hibernate.ddl-auto=validate` ensures Hibernate verifies at startup that JPA entities match the migrated PostgreSQL tables without ever auto-modifying production schemas.
2. **AES-256-GCM + User-ID AAD Binding for Refresh Tokens (`TokenEncryptionService`):**
   - Uses `AES/GCM/NoPadding` (authenticated encryption) so database tampering or key mismatch fails immediately with an authentication tag error.
   - Binds `"user:<userId>"` as GCM Additional Authenticated Data (AAD) so a ciphertext copied from one user's row into another user's row fails authentication on decryption.
   - New users are persisted first in `UserOAuthService` so PostgreSQL assigns `user.getId()` before encrypting the refresh token.
   - Generates a fresh 12-byte random IV per encryption so identical tokens never produce identical ciphertexts.
   - Stores payloads as `v1:<base64-iv>:<base64-ciphertext-and-tag>` so future key rotation can introduce `v2:` without breaking existing records.
   - Fails fast at startup if `TOKEN_ENCRYPTION_KEY` is missing or not 32 bytes (no hardcoded fallback secret).
3. **Offline OAuth2 Refresh Tokens & Token Refresh (`SecurityConfig`, `GoogleCredentialService`):**
   - Spring Security's default OAuth2 authorization request does not send `access_type=offline` or `prompt=consent`. `SecurityConfig` customizes `OAuth2AuthorizationRequestResolver` to include both so Google issues a refresh token reliably.
   - `GoogleCredentialService` decrypts the PostgreSQL-stored refresh token and uses `UserCredentials.refreshIfExpired()` to mint fresh access tokens even across server restarts; `GoogleGmailClient` also forces one refresh and retries once if Gmail returns HTTP `401`.
4. **Database-Level Deduplication (`gmail_message_id UNIQUE`) & Fast Pre-Check (`GmailSyncService`):**
   - Pre-checking `existsByGmailMessageId` avoids unnecessary `messages.get` Gmail API calls for already-synced emails.
   - The database `UNIQUE` constraint on `emails.gmail_message_id` prevents duplicates even under concurrent Sync button clicks (`DataIntegrityViolationException` caught gracefully).
5. **HTML-to-Text & Quoted-Reply Stripping (`EmailBodyParser`):**
   - Prefers `text/plain` parts; falls back to `text/html` rendered cleanly via **Jsoup** (stripping `<style>`, `<script>`, `.gmail_quote`, `<blockquote>`) while preserving line breaks.
   - Strips common reply chains (`On ... wrote:`, `-----Original Message-----`, Outlook `From:/Sent:` headers, and `>` lines).
6. **Safe Logging & `toString()` Overrides:**
   `EmailMessage.toString()`, `AppUser.toString()`, and `ReplyDraft.toString()` omit email bodies, raw LLM payloads, and encrypted tokens, and services log only user IDs and message counts.
7. **PostgreSQL `TEXT` vs `@Lob`:**
   Large string fields use `@Column(columnDefinition = "TEXT")` instead of `@Lob` so Hibernate 6 validates cleanly against PostgreSQL `TEXT` columns rather than expecting `OID` large objects.

---

## Running & Testing (Phase 2)

### Prerequisites
- Java 17+ (project targets `--release 17`)
- Maven Wrapper (`./mvnw` / `.\mvnw.cmd` included)
- Docker & Docker Compose (for local PostgreSQL and Testcontainers DB integration tests)

### 1. Start PostgreSQL with Docker Compose
```powershell
cd d:\ai-email-assistant
docker compose up -d
```

### 2. Load `.env` on Windows PowerShell & Run the App
Spring Boot does not automatically read `.env` files. Load `.env` into your PowerShell session before starting the app:
```powershell
cd d:\ai-email-assistant
Get-Content .env | ForEach-Object {
    if ($_ -match '^\s*([^#][^=]*)\s*=\s*(.*)$') {
        $name = $matches[1].Trim()
        $val = $matches[2].Trim().Trim('"').Trim("'")
        [Environment]::SetEnvironmentVariable($name, $val, "Process")
    }
}
.\mvnw.cmd spring-boot:run
```
Ensure Google Cloud Console OAuth2 Authorized Redirect URI includes:
`http://localhost:8080/login/oauth2/code/google`

Then open `http://localhost:8080`, click **Sign in with Google**, and click **Sync Last 20 Emails** on `/inbox`.

### 3. Run All Unit, WebMvc & Testcontainers Tests
```powershell
.\mvnw.cmd test
```
- `TokenEncryptionServiceTest` — AES-256-GCM encryption, unique IVs, user-ID AAD cross-user rejection, tamper detection, key validation.
- `UserOAuthServiceTest` — persist-first user ID + AAD encryption and preservation of existing refresh tokens.
- `GoogleCredentialServiceTest` — decryption, missing/invalid tokens, refresh & forced-refresh error handling.
- `GoogleGmailClientTest` — Gmail API mocking, HTTP 401 refresh-and-retry-once, API/IO error wrapping.
- `EmailBodyParserTest` — `text/plain` vs Jsoup `text/html` extraction, quoted-reply stripping, date fallback.
- `GmailSyncServiceTest` — deduplication pre-check, concurrent `DataIntegrityViolationException` handling.
- `HomeControllerTest` & `InboxControllerTest` — offline OAuth2 authorization params, CSRF-protected `/inbox/sync`, flash messages.
- `EmailPersistenceIntegrationTest` — real `postgres:16-alpine` Testcontainer + Flyway + Hibernate validation.
