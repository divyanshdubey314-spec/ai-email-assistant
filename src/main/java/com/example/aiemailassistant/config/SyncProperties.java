package com.example.aiemailassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Email synchronization properties bound from {@code app.sync.*}.
 *
 * @param maxEmails Maximum number of recent inbox messages to fetch per sync (default 20).
 */
@ConfigurationProperties(prefix = "app.sync")
public record SyncProperties(int maxEmails) {

    public SyncProperties {
        if (maxEmails <= 0) {
            maxEmails = 20;
        }
    }
}
