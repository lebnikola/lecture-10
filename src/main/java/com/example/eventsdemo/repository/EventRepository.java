package com.example.eventsdemo.repository;

import com.example.eventsdemo.model.EventsByHour;
import com.example.eventsdemo.model.EventsByType;
import com.example.eventsdemo.model.TopUser;
import com.example.eventsdemo.model.UserEvent;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

/**
 * Вся работа с ClickHouse — обычный SQL через JdbcTemplate, как в лекции 5.
 * Никаких аннотаций маппинга: столбцы запроса становятся полями record'а.
 */
@Repository
public class EventRepository {

    private static final String INSERT = """
            INSERT INTO user_events (event_id, user_id, event_type, event_time)
            VALUES (?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbc;

    public EventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Одна пачка — один INSERT. В ClickHouse каждый INSERT создаёт на диске новую часть,
     * поэтому записывают редко и помногу, а не по одной строке.
     */
    public int insertBatch(List<UserEvent> events) {
        jdbc.batchUpdate(INSERT, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                UserEvent e = events.get(i);
                ps.setObject(1, e.eventId());
                ps.setLong(2, e.userId());
                ps.setString(3, e.eventType());
                ps.setObject(4, e.eventTime());
            }

            @Override
            public int getBatchSize() {
                return events.size();
            }
        });
        return events.size();
    }

    /** События по типам. */
    public List<EventsByType> eventsByType() {
        return jdbc.query("""
                SELECT event_type, count() AS events
                FROM user_events
                GROUP BY event_type
                ORDER BY events DESC
                """, new DataClassRowMapper<>(EventsByType.class));
    }

    /** События и уникальные пользователи по часам. */
    public List<EventsByHour> eventsByHour() {
        return jdbc.query("""
                SELECT
                    toStartOfHour(event_time) AS hour,
                    count() AS events,
                    uniq(user_id) AS users
                FROM user_events
                GROUP BY hour
                ORDER BY hour
                """, new DataClassRowMapper<>(EventsByHour.class));
    }

    /** Самые активные пользователи. */
    public List<TopUser> topUsers(int limit) {
        return jdbc.query("""
                SELECT user_id, count() AS events
                FROM user_events
                GROUP BY user_id
                ORDER BY events DESC
                LIMIT ?
                """, new DataClassRowMapper<>(TopUser.class), limit);
    }
}
