package com.example.aiemailassistant.domain;

/**
 * Classification of an extracted action item from an email.
 */
public enum ActionItemType {
    TASK,
    MEETING,
    FOLLOW_UP,
    DEADLINE,
    OTHER
}
