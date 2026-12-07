package com.example.eventsdemo.model;

/** Строка отчёта «топ пользователей»: user_id и count(). */
public record TopUser(long userId, long events) {
}
