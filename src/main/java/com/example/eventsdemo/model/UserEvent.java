package com.example.eventsdemo.model;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Одна строка таблицы user_events — та же, что мы видели в clickhouse-client.
 */
public record UserEvent(UUID eventId,
                        long userId,
                        String eventType,
                        LocalDateTime eventTime) {
}
