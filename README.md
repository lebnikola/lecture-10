# events-demo — Spring Boot + ClickHouse (демо к блоку 12 лекции)

Демо-проект к лекции «ClickHouse: колоночная СУБД» — то самое Java-приложение,
которое открывается на **слайде 24** и работает с той же таблицей `user_events`,
что мы создали руками в `clickhouse-client` (`demo_clickhouse.sql`).
Одни и те же данные читаются и консолью, и приложением.

## Структура (соответствие слайдам 24–26 и скрипту)

| Артефакт из лекции | Файл в проекте |
|---|---|
| Зависимости: `starter-web` + `starter-jdbc` + драйвер `clickhouse-jdbc` (классификатор `all`) | `pom.xml` |
| Четыре настройки: `url=jdbc:clickhouse://localhost:8123/default`, пользователь, пароль, драйвер | `src/main/resources/application.yml` |
| Модель `UserEvent` — record: `UUID`, `long`, `String`, `LocalDateTime` | `src/main/java/com/example/eventsdemo/model/UserEvent.java` |
| `insertBatch` через `batchUpdate`; отчёты через `query` | `.../repository/EventRepository.java` |
| Пять эндпоинтов: два на запись, три отчёта | `.../web/EventController.java` |
| Строки отчётов `EventsByType`, `EventsByHour`, `TopUser` | `.../model/` |
| Контейнер ClickHouse + таблица с миллионом событий при первом старте | `docker-compose.yml`, `init/01-init.sql` |

## Запуск

Нужны Docker и JDK 21+ (локальный Maven не обязателен — есть wrapper).

```bash
# 1. ClickHouse + демо-датасет (таблица и миллион событий создадутся при первом старте)
docker compose up -d

# 2. Приложение (вариант а: через Maven wrapper — скачает Maven сам)
./mvnw spring-boot:run

# Вариант б: собрать jar один раз и запускать без Maven
./mvnw package
java -jar target/events-demo-0.0.1-SNAPSHOT.jar
```

Проверка, что база готова (должно вернуть `1000000`):

```bash
docker exec -it events-demo-clickhouse clickhouse-client -q "SELECT count() FROM user_events"
```

### Если ClickHouse уже запущен командой `docker run` с лекции

Оба способа публикуют одни и те же порты 8123 и 9000, поэтому **одновременно** они не работают.
Если контейнер `clickhouse` с лекции запущен — шаг 1 пропустите, приложение подключится к нему.
Если `docker compose up -d` выдал `Bind for 0.0.0.0:8123 failed: port is already allocated`:
остановите лишний контейнер (`docker stop clickhouse`) и повторите `docker compose up -d` —
контейнер `events-demo-clickhouse` после ошибки остаётся в состоянии `created` и стартует с второго раза.

## Проверка curl'ом — как в лекции

```bash
# Запись: сгенерировать 100 000 событий и вставить одной пачкой
curl -X POST 'localhost:8080/api/events/generate?count=100000'

# Запись: готовая пачка в JSON (без eventId и eventTime — подставятся сами)
curl -X POST localhost:8080/api/events -H "Content-Type: application/json" \
  -d '[{"userId":42,"eventType":"click"},{"userId":7,"eventType":"purchase"}]'

# Отчёты — те же запросы, что в консоли
curl localhost:8080/api/reports/by-type
curl localhost:8080/api/reports/by-hour
curl "localhost:8080/api/reports/top-users?limit=5"
```

Порядок полей в ответе всегда один: сначала `inserted`, затем `elapsedMs` (это record, а не `Map`).

Ожидаемые ответы на контрольном прогоне (26.11.2026, Apple M1, в таблице было 10 000 000 строк):

| Запрос | Ответ |
|---|---|
| `generate?count=100000` — первый | `{"inserted":100000,"elapsedMs":446}` — приложение только что открыло соединения |
| `generate?count=100000` — второй | `{"inserted":100000,"elapsedMs":335}` |
| `POST /api/events`, 2 события | `{"inserted":2,"elapsedMs":7}` |
| `reports/by-type` | `[{"eventType":"click","events":3400504},{"eventType":"purchase","events":3399983},{"eventType":"view","events":3399515}]` — то же самое, что `GROUP BY` в консоли |
| `reports/by-hour` | 25 строк: `hour`, `events`, `users` |
| `reports/top-users?limit=5` | 5 строк: `userId`, `events` |

Миллисекунды от запуска к запуску гуляют примерно от 300 до 600 — это нормально, важен порядок величины.

## Замечания для лектора

- **Пароль обязателен.** В образе ClickHouse пользователь `default` без пароля
  пускает только локальные подключения — изнутри контейнера. Приложение ходит по
  сети, поэтому в `docker-compose.yml` (и в команде `docker run` из лекции) задан
  `CLICKHOUSE_PASSWORD=clickhouse`. Без него Spring Boot получит
  `Code: 194. Authentication failed`.
- **Пароль в консоли можно не вводить.** `clickhouse-client` внутри контейнера
  читает `CLICKHOUSE_PASSWORD` из окружения, поэтому работает короткая команда
  `docker exec -it events-demo-clickhouse clickhouse-client` (для лекционного
  контейнера — `docker exec -it clickhouse clickhouse-client`).
- **Часовой пояс.** Переменная `TZ` в `docker-compose.yml` — поменяйте на свой.
  Без неё сервер живёт по UTC, и отчёт «по часам» показывает время на несколько
  часов раньше. Приложение отправляет время в часовом поясе JVM, сервер хранит
  момент времени и показывает его в своём поясе — поэтому пояса должны совпадать.
- **Пачка = одна часть.** `jdbc.batchUpdate` с драйвером `clickhouse-jdbc` уходит
  в базу одним `INSERT`: после каждого запроса на запись в `system.parts`
  прибавлялась ровно одна часть. Проверка:
  ```sql
  SELECT count() FROM system.parts
  WHERE database = 'default' AND table = 'user_events' AND active
  ```
  Если вставок подряд много, фоновые слияния успевают склеивать части, и счётчик
  расти перестаёт — для демонстрации «одна пачка → одна часть» сравнивайте до и после
  двух-трёх вставок.
- **Данные стареют.** События в `init/01-init.sql` генерируются относительно
  `now()` на момент первого старта. Если контейнер поднимали накануне, отчёт
  «по часам» покажет вчерашние часы — это не ошибка. Чтобы обновить данные:
  `docker compose down -v && docker compose up -d`.
- **Генератор данных.** В `init/01-init.sql` пользователь, тип события и время
  сделаны через три разных генератора (`rand`, `rand64`, `randUniform`).
  В гайде документации, откуда взят пример, везде `rand()` — но одинаковые
  выражения ClickHouse вычисляет один раз на строку, и столбцы оказываются
  связанными (события ложатся в каждую двадцать четвёртую секунду, в отчёте по
  часам выходит 3 750 пользователей вместо 9 800). Для отчётов по всей таблице это
  незаметно, для срезов по времени — критично.
- **Версии.** Spring Boot 3.5.6 и Java 21 — как в демо лекции 9 (собиралось и
  запускалось на JDK 22). Драйвер `com.clickhouse:clickhouse-jdbc:0.11.2` с
  классификатором `all` — все зависимости внутри. Spring Data не используется:
  для ClickHouse достаточно `JdbcTemplate` и обычного SQL.
- **Предупреждение на JDK 22+.** В начале журнала может быть
  `WARNING: A restricted method in java.lang.foreign.Linker has been called` —
  это внутренняя библиотека сжатия драйвера, не ошибка, на работу не влияет.
- **Пересоздать базу с нуля:** `docker compose down -v && docker compose up -d`.
