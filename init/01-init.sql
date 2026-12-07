-- Таблица и миллион событий для демо-проекта.
-- Файл выполняется один раз — при первом старте контейнера,
-- пока том с данными пуст (каталог /docker-entrypoint-initdb.d).
-- SQL тот же, что выполняется руками на лекции (demo_clickhouse.sql, блок 10).

CREATE TABLE user_events (
    event_id UUID,
    user_id UInt32,
    event_type LowCardinality(String),
    event_time DateTime
) ENGINE = MergeTree
ORDER BY event_time;

INSERT INTO user_events
SELECT
    generateUUIDv4() AS event_id,
    rand() % 10000 AS user_id,
    arrayElement(['click', 'view', 'purchase'], toUInt32(rand64()) % 3 + 1) AS event_type,
    now() - INTERVAL toUInt32(randUniform(0, 86400)) SECOND AS event_time
FROM numbers(1000000);
