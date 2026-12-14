package com.example.aiemailassistant.repository;

import com.example.aiemailassistant.domain.ActionItem;
import com.example.aiemailassistant.domain.ActionItemType;
import com.example.aiemailassistant.domain.AppUser;
import com.example.aiemailassistant.domain.EmailMessage;
import com.example.aiemailassistant.domain.Priority;
import com.example.aiemailassistant.domain.TriageStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies Flyway migrations, Hibernate schema validation, and PostgreSQL constraints
 * against a real PostgreSQL container via Testcontainers.
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class EmailPersistenceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private EmailMessageRepository emailMessageRepository;

    @Test
    void persistsUserEmailAndActionItemsAndEnforcesUniqueGmailMessageId() {
        AppUser user = appUserRepository.save(new AppUser("alice@example.com", "sub-123", "Alice"));

        EmailMessage email = new EmailMessage(user, "gmail-msg-001");
        email.setSender("bob@example.com");
        email.setSubject("Q4 Roadmap Sync");
        email.setBodyText("Can we meet next week?");
        email.setReceivedAt(Instant.now());
        email.setPriority(Priority.HIGH);
        email.setTriageStatus(TriageStatus.COMPLETED);
        email.addActionItem(new ActionItem("Schedule Q4 roadmap meeting", LocalDate.now().plusDays(3), ActionItemType.MEETING));

        EmailMessage saved = emailMessageRepository.saveAndFlush(email);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getActionItems()).hasSize(1);
        assertThat(emailMessageRepository.existsByGmailMessageId("gmail-msg-001")).isTrue();

        EmailMessage duplicate = new EmailMessage(user, "gmail-msg-001");
        duplicate.setSubject("Duplicate attempt");

        assertThatThrownBy(() -> emailMessageRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
