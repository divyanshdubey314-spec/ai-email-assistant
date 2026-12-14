package com.example.aiemailassistant.repository;

import com.example.aiemailassistant.domain.ReplyDraft;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReplyDraftRepository extends JpaRepository<ReplyDraft, Long> {

    List<ReplyDraft> findByEmailIdOrderByCreatedAtDesc(Long emailId);
}
