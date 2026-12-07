package com.example.eventsdemo.model;

/** Строка отчёта «события по типам»: event_type и count(). */
public record EventsByType(String eventType, long events) {
}
