package com.example.eventsdemo.web;

import com.example.eventsdemo.model.EventsByHour;
import com.example.eventsdemo.model.EventsByType;
import com.example.eventsdemo.model.TopUser;
import com.example.eventsdemo.model.UserEvent;
import com.example.eventsdemo.repository.EventRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Пять эндпоинтов, как в скрипте лекции: два на запись и три отчёта.
 *
 * curl -X POST localhost:8080/api/events/generate?count=100000
 * curl localhost:8080/api/reports/by-type
 * curl localhost:8080/api/reports/by-hour
 * curl "localhost:8080/api/reports/top-users?limit=5"
 */
@RestController
@RequestMapping("/api")
public class EventController {

    /** Те же три типа события и те же 10 тысяч пользователей, что и в SQL-генераторе из консоли. */
    private static final String[] TYPES = {"click", "view", "purchase"};
    private static final int USERS = 10_000;
    private static final int DAY_SECONDS = 24 * 3600;

    private final EventRepository repository;

    public EventController(EventRepository repository) {
        this.repository = repository;
    }

    /** Ответ на запись: сколько строк вставлено и за сколько миллисекунд (порядок полей в JSON всегда такой). */
    public record InsertResult(int inserted, long elapsedMs) {
    }

    /** Запись готовой пачки: тело запроса — JSON-массив событий. */
    @PostMapping("/events")
    public InsertResult insert(@RequestBody List<UserEvent> events) {
        List<UserEvent> batch = events.stream().map(EventController::fillGaps).toList();
        long elapsedMs = timed(() -> repository.insertBatch(batch));
        return new InsertResult(batch.size(), elapsedMs);
    }

    /** Генерирует count случайных событий и записывает их одной пачкой. */
    @PostMapping("/events/generate")
    public InsertResult generate(@RequestParam(defaultValue = "100000") int count) {
        List<UserEvent> batch = randomEvents(count);
        long elapsedMs = timed(() -> repository.insertBatch(batch));
        return new InsertResult(batch.size(), elapsedMs);
    }

    /** Отчёт «события по типам» — тот же запрос, что мы выполняли в консоли. */
    @GetMapping("/reports/by-type")
    public List<EventsByType> byType() {
        return repository.eventsByType();
    }

    /** Отчёт «события и пользователи по часам». */
    @GetMapping("/reports/by-hour")
    public List<EventsByHour> byHour() {
        return repository.eventsByHour();
    }

    /** Отчёт «самые активные пользователи». */
    @GetMapping("/reports/top-users")
    public List<TopUser> topUsers(@RequestParam(defaultValue = "10") int limit) {
        return repository.topUsers(limit);
    }

    /** Не хватает идентификатора или времени — подставляем, чтобы вставка не падала. */
    private static UserEvent fillGaps(UserEvent e) {
        return new UserEvent(
                e.eventId() != null ? e.eventId() : UUID.randomUUID(),
                e.userId(),
                e.eventType(),
                e.eventTime() != null ? e.eventTime() : LocalDateTime.now());
    }

    private static List<UserEvent> randomEvents(int count) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        LocalDateTime now = LocalDateTime.now();
        List<UserEvent> events = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            events.add(new UserEvent(
                    UUID.randomUUID(),
                    rnd.nextInt(USERS),
                    TYPES[rnd.nextInt(TYPES.length)],
                    now.minusSeconds(rnd.nextInt(DAY_SECONDS))));
        }
        return events;
    }

    private static long timed(Runnable action) {
        long started = System.nanoTime();
        action.run();
        return (System.nanoTime() - started) / 1_000_000;
    }
}
