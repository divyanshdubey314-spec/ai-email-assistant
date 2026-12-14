package com.example.aiemailassistant.repository;

import com.example.aiemailassistant.domain.ActionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActionItemRepository extends JpaRepository<ActionItem, Long> {

    List<ActionItem> findByEmailId(Long emailId);
}
