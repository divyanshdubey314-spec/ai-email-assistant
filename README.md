# AI Email Assistant (Gmail + Google Calendar)

A Spring Boot 3 / Java 17 web application that connects to Gmail and Google Calendar via OAuth2, triages incoming emails using a pluggable LLM client (`LlmClient`), extracts structured action items, and proposes reply drafts with free/busy meeting slots. **All external actions (creating Gmail drafts or Calendar events) require explicit human approval.**

---

## Phased Build Plan

- **Phase 1 (Current):** Project skeleton, Docker Compose PostgreSQL, Flyway migrations, JPA domain model, AES-256-GCM refresh-token encryption at rest, unit & Testcontainers DB tests.
- **Phase 2:** Google OAuth2 login (minimum scopes) + encrypted refresh-token persistence + deduplicated Gmail sync (`gmail_message_id`).
- **Phase 3:** `LlmClient` abstraction, prompt-injection isolation for untrusted email content, JSON Schema validation, retry-once + `priority=low` fallback.
- **Phase 4:** Google Calendar Free/Busy slot suggestion, human-approved Gmail draft & Calendar event creation, Thymeleaf inbox/detail/side-panel UI with filters.

---

## Architecture & Key Design Decisions (Interview Notes)

1. **Flyway + `ddl-auto: validate`:**
   Flyway (`src/main/resources/db/migration/V1__init_schema.sql`) is the single source of truth for database schema changes. Setting `spring.jpa.hibernate.ddl-auto=validate` ensures Hibernate verifies at startup that JPA entities match the migrated PostgreSQL tables without ever auto-modifying production schemas.
2. **AES-256-GCM + User-ID AAD Binding for Refresh Tokens (`TokenEncryptionService`):**
   - Uses `AES/GCM/NoPadding` (authenticated encryption) so database tampering or key mismatch fails immediately with an authentication tag error.
   - Binds `"user:<userId>"` as GCM Additional Authenticated Data (AAD) so a ciphertext copied from one user's row into another user's row fails authentication on decryption.
   - Generates a fresh 12-byte random IV per encryption so identical tokens never produce identical ciphertexts.
   - Stores payloads as `v1:<base64-iv>:<base64-ciphertext-and-tag>` so future key rotation can introduce `v2:` without breaking existing records.
   - Fails fast at startup if `TOKEN_ENCRYPTION_KEY` is missing or not 32 bytes (no hardcoded fallback secret).
3. **Database-Level Deduplication (`gmail_message_id UNIQUE`):**
   `emails.gmail_message_id` has a `UNIQUE` constraint so repeated email syncs remain idempotent even under concurrent requests.
4. **Safe Logging & `toString()` Overrides:**
   `EmailMessage.toString()` omits `bodyText` and `rawTriageJson`, and `AppUser.toString()` omits `encryptedRefreshToken`, preventing accidental leaks of email bodies or credentials into logs.
5. **PostgreSQL `TEXT` vs `@Lob`:**
   Large string fields use `@Column(columnDefinition = "TEXT")` instead of `@Lob` so Hibernate 6 validates cleanly against PostgreSQL `TEXT` columns rather than expecting `OID` large objects.

---

## Running & Testing (Phase 1)

### Prerequisites
- Java 17
- Maven 3.9+ (or IntelliJ IDEA bundled Maven)
- Docker & Docker Compose (for local PostgreSQL and Testcontainers DB integration tests)

### 1. Configure Environment Variables
Copy `.env.example` to `.env` and generate a 32-byte Base64 encryption key:
```bash
cp .env.example .env
openssl rand -base64 32
```
Set `TOKEN_ENCRYPTION_KEY` (and DB credentials if changed) in your shell or IDE run configuration.

### 2. Start PostgreSQL with Docker Compose
```bash
cd d:\ai-email-assistant
docker compose up -d
```

### 3. Run Unit & Testcontainers Tests
```bash
mvn test
```
- `TokenEncryptionServiceTest` — unit tests for AES-256-GCM encryption, unique IVs, tamper detection, wrong-key rejection, and key validation.
- `HomeControllerTest` — `@WebMvcTest` verifying landing page & `/health`.
- `EmailPersistenceIntegrationTest` — spins up a real `postgres:16-alpine` Testcontainer, runs Flyway `V1__init_schema.sql`, validates Hibernate schema mappings, and verifies the unique `gmail_message_id` constraint.

### 4. Run the Application Locally
```bash
mvn spring-boot:run
```
Then open `http://localhost:8080` or check `http://localhost:8080/health`.
