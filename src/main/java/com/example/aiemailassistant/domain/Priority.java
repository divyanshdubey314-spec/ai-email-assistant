package com.example.aiemailassistant.domain;

/**
 * Triage priority assigned by the LLM pipeline (or defaulted to {@link #LOW} on fallback).
 */
public enum Priority {
    HIGH,
    MEDIUM,
    LOW
}
