package com.example.aiemailassistant.repository;

import com.example.aiemailassistant.domain.EmailMessage;
import com.example.aiemailassistant.domain.Priority;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmailMessageRepository extends JpaRepository<EmailMessage, Long> {

    boolean existsByGmailMessageId(String gmailMessageId);

    Optional<EmailMessage> findByGmailMessageId(String gmailMessageId);

    List<EmailMessage> findByUserIdOrderByReceivedAtDesc(Long userId);

    List<EmailMessage> findByUserIdAndPriorityOrderByReceivedAtDesc(Long userId, Priority priority);

    @Query("""
            SELECT DISTINCT e FROM EmailMessage e
            JOIN e.actionItems a
            WHERE e.user.id = :userId
            ORDER BY e.receivedAt DESC
            """)
    List<EmailMessage> findEmailsWithActionItems(@Param("userId") Long userId);
}
