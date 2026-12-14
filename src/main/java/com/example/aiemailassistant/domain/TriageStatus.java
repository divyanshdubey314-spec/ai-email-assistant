package com.example.aiemailassistant.domain;

/**
 * Processing lifecycle of an email through the LLM triage pipeline.
 */
public enum TriageStatus {
    PENDING,
    COMPLETED,
    FAILED_FALLBACK
}
