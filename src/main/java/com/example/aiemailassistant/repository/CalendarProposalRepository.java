package com.example.aiemailassistant.repository;

import com.example.aiemailassistant.domain.CalendarProposal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CalendarProposalRepository extends JpaRepository<CalendarProposal, Long> {

    List<CalendarProposal> findByEmailIdOrderByCreatedAtDesc(Long emailId);
}
