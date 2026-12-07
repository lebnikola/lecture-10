package com.example.eventsdemo.model;

import java.time.LocalDateTime;

/** Строка отчёта «события по часам»: toStartOfHour(event_time), count() и uniq(user_id). */
public record EventsByHour(LocalDateTime hour, long events, long users) {
}
