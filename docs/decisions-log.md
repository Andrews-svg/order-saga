# Журнал решений — order-saga

**Проект:** order-saga — OMS Transactional Core
**Создан:** 14.11.2026
**Статус:** живой документ

## Правила ведения

- Каждое архитектурное решение — запись с датой, альтернативами и обоснованием.
- Изменение ранее принятого решения — **новая** запись, не правка старой (история важна).
- Решение без записи — не решение.

## M0 — Foundation

| Дата | Решение | Альтернативы | Почему |
|---|---|---|---|
| 14.11.2026 | Gradle Wrapper 8.14 | Глобальный Gradle | Фиксация версии для всех участников; `gradlew` скачивает нужную версию |
| 14.11.2026 | JDK 21 через `JAVA_HOME`, без `org.gradle.java.home` в `gradle.properties` | Путь в properties | Локальный Windows-путь ломает Linux CI |
| 14.11.2026 | Multi-stage Dockerfile для каждого сервиса | Один общий Dockerfile | Каждый сервис — свой образ; кэш слоёв переиспользуется |
| 14.11.2026 | Kafka `apache/kafka:3.8.1` (KRaft) | Confluent, Zookeeper | Без Zookeeper; official образ; KRaft production-ready |
| 14.11.2026 | Kafka healthcheck: `/opt/kafka/bin/kafka-topics.sh` + `start_period: 60s` | Голый `kafka-topics.sh` | Путь не в PATH контейнера; KRaft требует времени на выборы лидера |
| 14.11.2026 | Порты сервисов: 8081 / 8082 / 8083 / 8084 | Один порт + маршрутизация | Каждый сервис — отдельный процесс, отдельный порт |
| 14.11.2026 | `notification-service` — без БД, без `depends_on` к PostgreSQL | С БД | ТЗ 5.5: уведомления — побочный эффект, дубли допустимы |
| 14.11.2026 | CI: один шаг `./gradlew build` | Сразу все тесты, smoke, публикация | «CI по этапам»: шаг добавляется, когда может быть зелёным по факту |
| 14.11.2026 | `gradlew` с битом `100755` в git | Только `gradlew.bat` для Windows | Linux CI: `./gradlew: Permission denied` без бита |

## M1 — product-service

| Дата | Решение | Альтернативы | Почему |
|---|---|---|---|
| 15.11.2026 | `Product` PK — UUID, генерируется приложением (`UUID.randomUUID()`) | `BIGSERIAL`, `@GeneratedValue(AUTO)` | Распределённая система: id известен до commit, нет коллизий между сервисами, id = бизнес-ключ продукта |
| 15.11.2026 | DTO (record) на границе REST, entity — внутри | Entity в контроллере | Слой: контракт API не привязан к JPA, нет lazy-прокси в JSON, безопаснее (нет утечки полей) |
| 15.11.2026 | `@RestControllerAdvice` + `ErrorResponse` для 404/400 | try/catch в контроллере | Единая точка обработки ошибок, единый контракт ответа, не дублируется в каждом методе |
| 17.11.2026 | `@ServiceConnection` для Testcontainers | `@DynamicPropertySource` вручную | Boot 3.1+ сам связывает контейнер с properties, меньше кода, нет дублей bootstrap-адресов |
| 17.11.2026 | Unit (Mockito) + integration (Testcontainers) — разные слои | Только integration | Unit быстрые (0.35s), ловят логику; integration ловят JPA/Flyway/HTTP. Слои не смешиваются |

## M2 — inventory-service

| Дата | Решение | Альтернативы | Почему |
|---|---|---|---|
| 20.11.2026 | Singleton Testcontainers: `static { POSTGRES.start(); }` в abstract, без `@Testcontainers`/`@Container` | `@Testcontainers` на abstract | `@Container` в abstract не singleton: 2 наследника → перезапуск контейнера → `Hikari total=0`, `ConnectException`, 4m13s → 30s |
| 20.11.2026 | Идемпотентность: SHA-256 payload hash + cached response + 409 при mismatch | Дедуп по ключу, без хэша | Повтор с тем же телом — кэш; с другим телом — 409, не «тихо перезаписали». Контракт явный |
| 22.11.2026 | Outbox пишется в **одной транзакции** с бизнес-изменением (`OutboxService.record`) | Асинхронная запись, Kafka Transactions | Гарантия at-least-once: БД и намерение отправить атомарны. Kafka Transactions не решают окно с БД |
| 22.11.2026 | Relay — `@Scheduled` + `findByStatusOrderByCreatedAtAsc` | CDC, Debezium, Kafka Transactions | Проще, нет внешней инфраструктуры, достаточно для MVP. SKIP LOCKED — следующий шаг при нагрузке |
| 23.11.2026 | `spring-kafka` + `@ServiceConnection` для Kafka Testcontainers | Ручной `KafkaTemplate` конфиг | Boot-стиль, единообразие с Postgres |
| 25.11.2026 | A5.4: отключить `@Scheduled` в тестах через `application-test.properties` (`initial-delay=3600000`) | `@ConditionalOnProperty` на relay | Test-properties — точечно, не трогает прод-код. GAP NPE/race закрыт. `@ConditionalOnProperty` — backlog (B) |
| 27.11.2026 | `withImagePullPolicy(image -> System.getenv("CI") != null)` + убрать глобальный `testcontainers.image.pull=never` | Безусловный `never` (как было) | CI: pull (кэша нет → Docker 404 без pull). Локально: never (обход resolve-таймаута Docker 29, 9 мин → 44s). Глобальный `never` — ложный рычаг, не работал |

## Противоречие ТЗ 5.4 ↔ код (закрыто 27.11.2026)

| Дата | Решение | Альтернативы | Почему |
|---|---|---|---|
| 27.11.2026 | Привести код `inventory-service` к ТЗ 5.4: таблица `inventory`, поля `available_qty` + `reserved_qty` (вместо текущего `stock` с `total_quantity` + `reserved_quantity`). Действие — в backlog `A1-refactor`, до M3 | Оставить код (`stock`/`total_quantity`), обновить ТЗ | Модель `available_qty` прямее для OMS: резерв = `UPDATE ... WHERE available_qty >= :qty` — одна колонка в условии. Инвариант в БД проще: `CHECK (available_qty >= 0)`. ТЗ — авторское решение, код отклонился без записи — это GAP |

## M2 closed — inventory-service (28.11.2026)

**Факт:** M2 закрыт по 4×4 (ТЗ 4.8). Все шаги A1–A5 + A6 выполнены фактом.

- **Тесты:** 35 тестов, 10 suites (unit + Testcontainers PostgreSQL + Testcontainers Kafka). GREEN локально и в CI.
- **Мутации A5:** M-A5.1 KILLED (3 RED), M-A5.2 SURVIVED → тест `marksFailed_whenSendFutureFails` (async failedFuture) → KILLED (retest, 1 RED), M-A5.3 KILLED (2 RED). Все три доказаны.
- **Мутации A3/A4:** 5 KILLED, 2 SURVIVED → GAP A3.4 (race idempotency) / A4.4 (атомарность relay) — [backlog P0](backlog.md).
- **CI:** #52–#59 зелёные после фикса #48 (Kafka pull policy `System.getenv("CI") != null`). Коммит `9a318f2`.
- **README:** M2 «in progress» → «closed (28.11.2026)», 35 тестов, мутации A5.

**Открытые хвосты M2 (в backlog P0, до M3):** A1-refactor (ТЗ 5.4: `inventory`/`available_qty`), A3.4, A4.4.

## A1-refactor — приведение к ТЗ 5.4 (30.11.2026)

**Решение:** код приведён к ТЗ 5.4 — таблица `inventory`, поля `available_qty` + `reserved_qty` (вместо `stock`/`total_quantity`/`reserved_quantity`). Атомарность резерва — conditional UPDATE через `@Modifying @Query`, а не read-modify-write в Java.

| Аспект | Было | Стало | Почему |
|---|---|---|---|
| Таблица | `stock` | `inventory` | ТЗ 5.4 — авторское решение |
| Поля | `total_quantity` + `reserved_quantity` | `available_qty` + `reserved_qty` | Прямая модель: «можно N?» → `available_qty >= N` |
| Инвариант | `CHECK (reserved <= total)` | `CHECK (available >= 0)` + `CHECK (reserved >= 0)` | Проще, каждое поле само по себе валидно |
| Резерв | `findById` → проверка в коде → `save` | `UPDATE ... WHERE available_qty >= :qty` (0 строк = отказ) | **Атомарно** — row lock в БД, race закрыта (ТЗ 5.4) |
| Release | то же | `UPDATE ... WHERE reserved_qty >= :qty` | Атомарно |
| Flyway | V1 (`stock`) | V1 переписан (`inventory`) | Проект до прода, чистая история. На старых локальных БД: `docker compose down -v` |
| API-контракт | `totalQuantity`/`reservedQuantity`/`availableQuantity` | то же (DTO не меняли) | Обратная совместимость API |
| `InsufficientStockException` | `available` из read | `available` из `findById` после 0 rows | Реальное число в сообщении |

**Тесты:** 36 GREEN (10 suites). `StockServiceTest` → `InventoryServiceTest`, mock `InventoryRepository.reserve/release` → `int` (1 = успех, 0 = отказ), `findById` для чтения результата.

## A3.4 — race idempotency, GAP подтверждён (01.12.2026)

**Факт:** race-тест `reserve_sameKeyConcurrent_*` (2 потока, `CountDownLatch`) → `reservedQty=60`, оба потока 2xx. Двойной резерв, M-A3.3 SURVIVED подтверждён.

**Причина:** `IdempotencyKey` — `@Id` non-null, `save()` → `merge()` (UPDATE). Второй поток видит запись первого после commit → UPDATE, не INSERT → PK conflict не возникает.

**План фикса:** `Persistable<String>` (`isNew()` по `createdAt==null`) → `persist()` → PK conflict → `catch DataIntegrityViolationException` + `@Transactional(REQUIRES_NEW)` re-read + `Awaitility`. Тест — `@Disabled` до фикса, включить после.

**Почему `@Disabled`, а не commit RED:** CI не должен быть красным. GAP зафиксирован в backlog P0 + decisions-log, тест — доказательство, ждёт фикса.

**A3.4 closed (01.12.2026):** реализовано: `IdempotencyKey implements Persistable<String>` (`isNew()` по `createdAt==null`) → `save()` = `persist()` (INSERT, не merge). `IdempotencyService.execute` без `@Transactional` (outer), вызовы `helper.readExisting`/`helper.doExecute` через **отдельный bean** `IdempotencyTxHelper` (Spring proxy, транзакция работает — self-invocation бы не дал). `catch DataIntegrityViolationException` → `readExisting` в новой транзакции → resolve. `Awaitility` не понадобился: второй поток после PK conflict видит запись первого через новую транзакцию. Тест `reserve_sameKeyConcurrent_*` — GREEN, M-A3.4 KILLED.

## A4.4 — per-event атомарность outbox-relay (01.12.2026)

**Контекст:** relay читал PENDING и слал в Kafka. `@Transactional` на батч был снят в `b5dee03` при добавлении Kafka send. GAP: падение сохранения статуса одного события обрывало обработку остальных (исключение из `save(FAILED)` вылетало из `for`).

**Решение (B):**
- `publishPending` — без `@Transactional`. Kafka send = внешний I/O: в транзакции держал бы коннект/локи до 10s×N, плюс рассинхрон (Kafka приняла — БД откатили).
- `OutboxEventTxHelper` — новый bean, `@Transactional` на `markSent(Long id)` / `markFailed(Long id)`. Атомарность per-event: SENT+sentAt либо FAILED для одной строки.
- `publishOne`: send → `markSent`; catch → `markFailed` **в собственном try/catch** — сбой markFailed логируется, батч продолжается.
- Гарантия — at-least-once, дубли гасит consumer (`IdempotencyKey`).

**Альтернативы:** A — try/catch вокруг `save(FAILED)` без TxHelper (дешевле, но атомарность «на честном слове» каждого save); C — отложить (отвергнуто: GAP дешёвый).

**Факт:** `OutboxRelayRollbackIntegrationTest` RED до фикса → GREEN после; M-A4.4 KILLED; 38 GREEN локально.

## M3.1 — order-service: инфраструктура, домен, repository (02.12.2026)

**Замысел:** `order-service` — не CRUD-каталог как product, а **оркестратор саги**. Домен пишется под машину состояний (ТЗ 6), а не по образцу соседнего сервиса.

**Структура (ТЗ 5.3, стр. 196–234):**
- `orders` + `order_items` (`@OneToMany(cascade=ALL, orphanRemoval=true)` — агрегат `Order` грузится целиком).
- `saga_state` — отдельная сущность: `current_step NOT NULL` (ТЗ 216), `payload JSONB`.
- `processed_messages` — таблица дедупликации consumer (для M3.6).
- `outbox` — `UUID id`, `payload JSONB`, `published_at` (не `status`, как в inventory), partial index `WHERE published_at IS NULL`.

**Компромиссы (🟡, осознанно):**
- CHECK на `orders.status` и `saga_state.status` — в ТЗ не указаны. Добавлены: инварианты саги — часть замысла, дешёвая защита в БД. Дубль с enum в Java (двойной барьер).
- Доп. индексы `idx_orders_customer_id`, `idx_orders_status` — не в ТЗ, для запросов саги.
- `@EntityGraph(attributePaths="items")` на override `findById` — канон агрегата DDD: `Order` всегда грузится с items. Отдельный `findByIdWithItems` не подошёл: Spring Data парсит имя как свойство (`PropertyReferenceException`).

**Факт:**
- `@JdbcTypeCode(SqlTypes.JSON)` на `payload` (SagaState, OutboxEvent) — без этого Hibernate шлёт VARCHAR в jsonb-колонку → `SQLGrammarException` (факт RED).
- `V1__init.sql` = ТЗ 5.3 + CHECK-инварианты; 5 таблиц, 6 индексов.
- Тесты: 3/3 GREEN. M3.1 CHECK-мутация → KILLED (1/3 RED, точечно).

## M3.2 — POST /orders: Order + SagaState в одной транзакции (03.12.2026)

**Замысел:** вход в сагу — атомарная запись агрегата `Order(CREATED)` и `SagaState(STARTED, current_step=CREATE_ORDER)` в одной транзакции. Если сага не создалась — заказа нет. Это outbox-паттерн на входе: намерение и агрегат фиксируются вместе (ТЗ 6.2, шаг 1).

**Решения:**
- `totalAmount` вычисляется из `items` (цена × qty), не берётся от клиента. Деньгам клиента не доверяем.
- DTO — `record` + Jakarta Validation (`@NotEmpty` items, `@Positive` qty, `@DecimalMin("0.0")` price). `@Valid` на controller → 400 до сервиса.
- `@Transactional` на `createOrder` (propagation `REQUIRED` — канон для write-операции).
- Ответ: `201 Created` + `{orderId, status: CREATED}`. `CONFIRMED` — конец саги (M3.5), не сейчас (ТЗ 375).
- `Idempotency-Key` для POST /orders — **post-MVP** (ТЗ 437, 449), не делаем.

**Факт:**
- 7/7 GREEN (3 repository + 3 controller + 1 transactionality).
- M3.2 мутация `@Transactional`: 1-й прогон SURVIVED (GAP в тестах) → тест атомарности добавлен → retest KILLED (RED на count()≠0).
- 🟡 WIP-коммит от 02.12 (квота 22%) снят: M3.2 фиксируется одним коммитом после мутации, как канон требует.

## M3.3 — sync-шаг «проверка каталога» (03.12.2026)

**Замысел:** первый шаг саги после `STARTED` — синхронная проверка каталога `GET /products/{id}`. Успех → `saga: PRODUCT_CHECKED`; 404/timeout → `saga: FAILED`, `orders: CANCELLED`, ответ 422 (ТЗ 6.2 шаг 2, 6.3).

**Архитектурное решение (A, 🟢 канон):** транзакции по границам, HTTP — между ними (тот же паттерн, что A4.4).
- `createOrder` — **без** `@Transactional`. HTTP-вызов в транзакции = антипаттерн (внешний I/O, локи, откат БД не откатит HTTP).
- `OrderTxHelper` (новый bean, как `OutboxEventTxHelper`/`IdempotencyTxHelper`): `createOrderAndSaga` (TX1), `markProductChecked` (TX2), `markFailed` (TX2′ — saga FAILED + order CANCELLED).
- `ProductClient` — `RestClient` (Spring 6.1, sync). `onStatus(4xx)` → `ProductNotFoundException` (404 от product-service).
- `GlobalExceptionHandler` → 422 `{error: product_not_found}` (ТЗ 385: «422 или 404», выбрали 422 — клиент дал валидный запрос, но товара нет).
- URL: `product-service.url=${PRODUCT_SERVICE_URL:http://localhost:8081}` (конфиг, не хардкод).
- В `application.properties` для тестов — URL из WireMock (`@DynamicPropertySource`).

**Тесты:**
- `AbstractIntegrationTest` + WireMock (реальный HTTP, дефолтный stub 200 на `/products/*`) — канон: проверяем десериализацию и 404 по-настоящему.
- `OrderControllerIntegrationTest`: saga → `PRODUCT_CHECKED`/`CHECK_CATALOG` (было `STARTED`/`CREATE_ORDER`).
- `OrderCatalogCheckCompensationIntegrationTest`: 404 → 422, order CANCELLED, saga FAILED (компенсация A).

**Факт:**
- 8/8 GREEN (3 repository + 3 controller + 1 transactionality + 1 compensation).
- M3.3 мутация `markFailed` → KILLED с первого прогона (RED 1/1, order остался CREATED).
- 🟡 WireMock `wiremock-standalone:3.9.1` — единственная новая test-зависимость. Альтернатива `MockRestServiceServer` отвергнута: мокает на уровне `RestTemplate`, не проверяет реальный HTTP/404.

## M3.4.1 — inventory: таблица `reserves` (05.12.2026)

**Замысел:** компенсация B (ТЗ 6.4) требует знать, какие резервы сделаны по заказу, чтобы отменить все. Без таблицы `reserves` с `order_id` это невозможно. Восстанавливаем ТЗ 5.4.

**Решения:**
- V4 `reserves(id, order_id, product_id, qty, status, created_at)` — ТЗ 5.4 стр. 245–255, 1:1.
- 🟡 `status` CHECK `ACTIVE/RELEASED` — в ТЗ не указан. Добавлен: инвариант жизненного цикла резерва. Дубль с enum в Java (двойной барьер). Запись в decisions-log.
- Индексы `idx_reserves_order_id`, `idx_reserves_status` — для компенсации и recovery.
- `ReserveRepository.findByOrderId` — для компенсации (все резервы заказа) и M3.6 (release по orderId).

**Факт:**
- 2/2 GREEN (`saveAndFindByOrderId`, `save_rejectsInvalidStatus_byCheckConstraint`).
- M3.4.1 мутация CHECK → KILLED (RED 1/2, точечно).

**GAP (backlog P1):** `GAP-inv-reserves` частично закрыт (таблица есть). Остаётся: `orderId`/`reserveId` в существующем `POST /inventory/reserve` и новый plural `POST /inventory/reserves` — подшаг 2 (M3.4.2).

## M3.4.2 — inventory: plural `POST /inventory/reserves` (05.12.2026)

**Замысел:** один вызов на заказ — `orderId` + `items[]` → `reserveIds[]`. Partial reserve (ТЗ 398): при 409 на item N уже зарезервированные остаются `ACTIVE`, ответ 409 с `reservedItems[]` — order-service компенсирует их (payload `reserveIds[]`).

**Решения:**
- `ReserveTxHelper.reserveOne` — `@Transactional` per-item (каждый reserve = своя TX, атомарности на batch нет — ТЗ 398 явно про частичный резерв).
- `ReserveBatchService` — цикл по items, `InsufficientStockException` → `PartialReserveException(orderId, reservedItems, cause)`.
- `GlobalExceptionHandler` + handler → 409 `ReserveBatchConflictResponse` (orderId, reason=`inventory_unavailable`, reservedItems[]).
- Per-item `/inventory/reserve` оставлен как есть (для обратной совместимости).

**Факт:** 3/3 GREEN; M3.4.2 мутация reserve-save → KILLED (2/3 RED). `GAP-inv-reserves` **закрыт** полностью (V4 + plural endpoint).

## M3.4.3 — order: InventoryClient, RESERVED / COMPENSATING (05.12.2026)

**Замысел:** sync-шаг 3 саги (ТЗ 6.2 шаг 3): после каталога — `POST /inventory/reserves` с `orderId` + `items[]`. Успех → `saga: RESERVED` (payload `reserveIds[]`). 409 → `saga: COMPENSATING` (payload `reserveIds[]`), ответ клиенту 409 `inventory_unavailable` (ТЗ 6.4, 400).

**Решения:**
- `InventoryClient` — `RestClient`, контракт = plural endpoint inventory (M3.4.2). 4xx (`onStatus`) → `PartialReserveException(orderId, reserveIds)`.
- `OrderTxHelper.markReserved(sagaId, reserveIds)` и `markCompensating(sagaId, reserveIds)` — per-event TX, payload через `ObjectMapper` (JSONB). `reserveIds[]` в payload — по ТЗ 398.
- `OrderService`: `createOrder` без `@Transactional` (канон A4.4/M3.3), HTTP между транзакциями: catalog → reserve; 409 → `markCompensating` → rethrow.
- `GlobalExceptionHandler`: `PartialReserveException` → 409 `inventory_unavailable` (orderId + reserveIds).

**Компромиссы (🟡, осознанно):**
- `spring.http.client.factory=simple` в `application-test.properties` — JDK `HttpClient` по умолчанию шёл HTTP/2 → 409 обрывался `EOFException` (EOF reached while reading) → 500. Фикс: HTTP/1.1 для внутренних sync-вызовов. **Канон для sync REST между сервисами** — HTTP/1.1; HTTP/2 нужен для внешних high-RPS. **Запись в decisions-log.**
- `@DirtiesContext(AFTER_CLASS)` на `OrderServiceTransactionalityIntegrationTest` — тест с `@MockitoSpyBean SagaStateRepository.save` мог влиять на соседние тесты. В итоге причина была не в протечке spy (это HTTP/2), но изоляция контекста — правильная гигиена. Оставляем.
- `InventoryClient.PartialReserveException` при 409 шлёт `reserveIds=List.of()` — тело 409 (`reservedItems[].reserveId`) **не парсится**. Это GAP `GAP-order-partial-reserve-ids`, условие возврата — M3.6 (компенсация частичного резерва). Не блокер M3.4.3: сейчас тест проверяет `COMPENSATING` + `payload contains reserveIds`, а не содержимое. **В backlog P1.**

**Факт:**
- 9/9 GREEN (M3.2 3 + M3.3 1 + M3.4.1 3 + M3.4.3 1 + M3.4.2 1 + transactionality 1 — по XML 5 suites).
- M3.4.3 мутация `markCompensating` → KILLED (RED 1/1, saga осталась PRODUCT_CHECKED).
- Найдено по ходу: HTTP/2 EOF-баг (не код), GAP-order-partial-reserve-ids (записан).

## M3.4.4 — order: парсинг 409-тела (05.12.2026)

**Замысел:** при 409 от `POST /inventory/reserves` тело содержит `reservedItems[].reserveId` — реальные уже зарезервированные позиции (ТЗ 398). Для компенсации частичного резерва (M3.6) эти id нужны в `saga_state.payload.reserveIds[]`. До M3.4.4 `InventoryClient` слал `List.of()` — GAP.

**Решения:**
- `InventoryClient.onStatus(409)` → `parseConflict(orderId, body)`: `objectMapper.readValue` в `ConflictBody(reservedItems[])`, извлечение `reserveId`, `PartialReserveException(orderId, ids)`.
- Пустое тело или ошибка парсинга → `List.of()` (не падаем, компенсация с пустым списком, лог warning).
- `spring.http.client.factory=simple` добавлен в **main** `application.properties` — HTTP/2 EOF-баг проявляется не только в тестах, но и в production на 409. **Канон:** HTTP/1.1 для внутренних sync REST.

**Факт:** 10/10 GREEN; M3.4.4 мутация parse → KILLED (RED 1/2). GAP-order-partial-reserve-ids **закрыт**.

## 404-body — product-service: проверка тела (06.12.2026)

**Замысел:** тест `getById_notFound_returns404` проверял только статус (`String`), тело `ErrorResponse` не верифицировалось — GAP: если `handleNotFound` вернёт неверный `path`/`error`, тест зелёный.

**Решение:** тест принимает `ErrorResponse`, 5 ассертов: `status`, `error`, `path`, `timestamp`, `message`. Мутация `path` → KILLED.

**Факт:** 10/10 GREEN; 404-body мутация KILLED (1/10 RED). Долг закрыт.

## Outbox PENDING assert — test-hygiene (06.12.2026)

**Замысел:** `OutboxIntegrationTest` ассертил `status == PENDING` жёстко. Сейчас relay отключён (`initial-delay-ms=3600000`), поэтому `PENDING` детерминирован. Но тест **fragile**: если relay включат (например, `initial-delay=0` для нового теста) — тест упадёт спонтанно, хотя код верный. Цель теста — «reserve создал outbox», а не «relay не успел».

**Решение:** `status` — `isIn("PENDING", "SENT")`; инвариант `sentAt != null ⇔ SENT`. Тайминг relay проверяет `OutboxRelayIntegrationTest` отдельно. Дубль не вводим.

**Почему без mutation-report:** это не coverage-фикс. Оба состояния (`PENDING`, `SENT`) легальны; мутация здесь flaky по природе (нужно включить relay → сам тест становится race). Канон: test-hygiene ≠ покрытие. Запись в decisions-log, не в mutation-report.

**Факт:** inventory 43/43 GREEN.

## Spring context count — гипотеза @TestPropertySource не подтвердилась (06.12.2026)

**Гипотеза (backlog P1):** `@TestPropertySource` в `OutboxRelayKafkaIntegrationTest` даёт +1 Spring context (HikariPool-3), убрать → контекстов станет меньше.

**Факт:** после удаления `@TestPropertySource` (свойства дублировали `application-test.properties`) — **4 HikariPool** (1/2/3/4), не 2. Гипотеза **НЕ подтвердилась**.

**Причина (факт из лога):** разные cache keys из-за комбинации фикстур в тестах: base `AbstractIntegrationTest` + Kafka (`AbstractKafkaIntegrationTest`) + `@MockitoBean KafkaTemplate` (`OutboxRelayIntegrationTest`) + `@MockitoSpyBean SagaStateRepository` (`OutboxRelayRollbackIntegrationTest`). Каждый уникальный mock/spy меняет cache key → новый контекст. Это Spring test cache, не баг.

**Что сделано:**
- `@TestPropertySource` удалён — чистка (свойства дублировали `application-test.properties`, объективно лишние).
- Долг переформулирован в P2: «Spring context count» — уменьшить count требует разбора cache key; эффект — скорость прогона, не корректность.

**Факт:** 43/43 GREEN после удаления. Урок: гипотеза ≠ факт. Проверяй, не упорствуй.

## @ConditionalOnProperty (B) — разделение логики и расписания relay (06.12.2026)

**Замысел:** в тестах `@Scheduled` relay отключался хаком `outbox.relay.initial-delay-ms=3600000` (таймер на час). Хрупко: (1) если кто-то поставит `initial-delay=0` для нового теста — relay побежит, `PENDING`-ассерт сломается; (2) конфиг-«магия» вместо явного выключателя. Решение из backlog 25.11: `@ConditionalOnProperty`.

**Ловушка (разведка 06.12):** 3 integration-теста `@Autowired OutboxRelay` и вызывают `publishPending()` вручную. Наивное `@ConditionalOnProperty` на весь `OutboxRelay` отключит bean → тесты упадут с `NoSuchBeanDefinitionException`.

**Решение — разделение ответственностей:**
- `OutboxRelay` — **логика** (`publishPending`), без `@Scheduled`, всегда создаётся. Тесты инжектят вручную.
- `OutboxRelayScheduler` — тонкая обёртка, только `@Scheduled` + вызов `outboxRelay.publishPending()`. `@ConditionalOnProperty(name="outbox.relay.enabled", havingValue="true", matchIfMissing=true)` — production не задаёт → `matchIfMissing` → scheduler работает. Тесты: `enabled=false` → scheduler не создаётся, логика доступна.
- `application-test.properties`: `outbox.relay.enabled=false`, таймер-хак (`initial-delay`) убран.

**Канон:** scheduler — отдельная ответственность (SRP). Логика тестируется напрямую, расписание — конфигом. Хак с таймером = «отключить будильник, поставив его на час вперёд» — работает, но неверно по смыслу.

**Факт:** 43/43 GREEN. test-hygiene, без мутации (не coverage).

## deprecated API — ConfluentKafkaContainer (06.12.2026)

**Замысел:** `AbstractKafkaIntegrationTest` использовал `org.testcontainers.containers.KafkaContainer` — deprecated в Testcontainers 1.21. Warning в каждом прогоне.

**Решение:** замена на `org.testcontainers.kafka.ConfluentKafkaContainer` (тот же образ `confluentinc/cp-kafka:7.6.1`). `withImagePullPolicy` не deprecated — оставлен без изменений (CI-conditional pull).

**Факт:** 43/43 GREEN, deprecated warning исчез (проверено `--rerun-tasks -Xlint:deprecation`).

## Kafka dual listener — host + internal (06.12.2026)

**Замысел:** Kafka advertised только `PLAINTEXT://localhost:9092`. Сервисы в Docker (`inventory-service`) не могут достучаться до `localhost:9092` — это их собственный контейнер, не Kafka. В production-режиме `docker compose up` inventory **не коннектился к Kafka**. Баг конфигурации.

**Решение — dual listener (стандарт Docker+host):**
- Kafka: `KAFKA_LISTENERS: PLAINTEXT://:9092,INTERNAL://:29092,CONTROLLER://:9093`; `KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092,INTERNAL://kafka:29092`; `KAFKA_INTER_BROKER_LISTENER_NAME: INTERNAL`; protocol map +INTERNAL.
- `inventory-service` в compose: `SPRING_KAFKA_BOOTSTRAP_SERVERS: kafka:29092` (env), `depends_on: kafka: service_healthy`.
- Хост (тесты, локальный запуск) — `localhost:9092` (fallback в `application.properties`); сервисы в Docker — `kafka:29092`.

**Факт:** `docker compose config` OK; стек healthy; `TCP OK to kafka:29092` из контейнера inventory; DNS resolve `kafka` → `172.19.0.5`.

## inventory 18.11 — закрыто по факту (06.12.2026)

**Формулировка долга (backlog P2):** «Падение inventory-service 18.11 — причина не установлена».

**Факт (git log 17–19.11):** 18.11 — день M1 (product-service). 14 коммитов: тесты, мутации M1–M10, README. Inventory в этот день ещё не существовал — M2 начался 20.11 (`ad9e624`). Формулировка ошибочна дважды: (1) не inventory, а product-service; (2) не «падение сервиса», а временный CI-фейл прогона M1.

**Решение:** закрыть как GAP документации. Код-баг не подтверждён, CI #52–#81 зелёные. Долг переформулирован и переведён в «Закрыто».

**Мета-урок:** долг без источника в репо (только ПАМЯТКА) — переформулировать по факту перед закрытием. ПАМЯТКА ≠ источник истины.

## Spring context count — принято как есть (06.12.2026)

**Контекст:** 4 HikariPool-контекста в inventory (1/2/3/4). Гипотеза @TestPropertySource опровергнута 06.12 (после удаления — 4, не 2).

**Причина (факт из лога):** разные cache keys из комбинации фикстур — base + Kafka + @MockitoBean KafkaTemplate + @MockitoSpyBean SagaStateRepository. Каждый уникальный mock/spy меняет cache key → новый контекст. Это Spring test cache, не баг.

**Решение:** принять как есть (🟢). Изоляция тестов — ценность выше скорости прогона. Разбор cache key — post-MVP, если скорость станет проблемой. Долг переведён в «Закрыто».

## M3.4.5 — outbox-model A: inventory → канон ТЗ 5.4 (06.12.2026)

**Контекст (долг P1 `outbox-model`):** модель `outbox` в inventory расходилась с ТЗ 5.4 — `BIGSERIAL id` + `status PENDING/SENT/FAILED` + `sent_at` + `TEXT payload`. ТЗ 5.3 (order) и 5.4 (inventory) предписывают **одну и ту же** модель: `UUID id`, `payload JSONB`, `published_at`, partial-индекс `WHERE published_at IS NULL`. Разведка 06.12 подтвердила: отклонение inventory от ТЗ — GAP соответствия, не осознанный компромисс. Развилка A/B/C → **A (канон)**, решение принято Шифу+Туди.

**Чем была плоха старая модель — семантика, не стиль:**
1. **`FAILED` — кладбище.** Relay выбирал только `PENDING`; при ошибке send `markFailed` → `FAILED`; механизма `FAILED→PENDING` не было. Событие терялось навсегда, хотя outbox обещает at-least-once (ТЗ 5.6).
2. **Два источника истины** (`status` + `sent_at`) могли разойтись — отсюда тест-инвариант `sentAt ⇔ SENT`, лечивший симптом.
3. `TEXT payload` — БД не валидировала JSON.
4. Full index `(status, created_at)` вместо partial.

**Решение (A, 🟢 канон ТЗ 5.4):**
- Flyway **V5** (`V5__outbox_align_tz.sql`): `DROP TABLE outbox` + `CREATE` по ТЗ 5.4 + partial-индекс. **Обоснование DROP+CREATE:** MVP, dev-стадия, outbox семантически — очередь, данных для сохранения нет. ALTER с конверсией `BIGSERIAL id → UUID` — переусложнение для MVP. Запись фиксирует выбор.
- Entity `OutboxEvent`: `UUID id`, `payload` — `@JdbcTypeCode(SqlTypes.JSON) String` + `columnDefinition="jsonb"`, `published_at`. `status`/`sent_at`/`STATUS_*` удалены.
- `OutboxEventRepository`: `JpaRepository<OutboxEvent, UUID>`, `findByPublishedAtIsNullOrderByCreatedAtAsc()`.
- `OutboxService.record`: `event.setId(UUID.randomUUID())` (app-generated, как PK-канон product/order).
- `OutboxEventTxHelper`: только `markPublished(UUID)` (`@Transactional`, `published_at = now()`). `markSent`/`markFailed` удалены.
- `OutboxRelay`: выборка `findByPublishedAtIsNull...`, `markPublished`, FAILED-ветка схлопнута до `log.warn` — `published_at` остаётся NULL → следующий тик повторит. **Настоящий at-least-once по ТЗ 5.6.**
- `OutboxRelayScheduler` — без изменений (SRP, B от 06.12).

**Supersedes A4.4 (осознанно):** A4.4 защищал per-event атомарность `markSent`/`markFailed` в try/catch. После A единственный writer в БД — `markPublished`, идемпотентный; падение `markPublished` безопасно (следующий тик повторит). Механика A4.4 больше не нужна. `OutboxRelayRollbackIntegrationTest` **удалён** — проверять нечего. Покрытие «батч продолжается при ошибке» переехало в `OutboxRelayUnitTest.publishPending_skipsFailedAndContinues_whenSendThrows`.

**Побочный эффект:** удаление `@MockitoSpyBean OutboxEventRepository` + `@MockitoBean KafkaTemplate` из rollback-теста снижает Spring context count на 1. Долг `Spring context count` (закрыт 06.12 как «принято») — переоценка в сторону «лучше»: часть cache keys ушла вместе с тестом.

**Тесты:** 6 файлов переписаны под ТЗ-модель, 1 удалён. `JSONB`-урок: payload при roundtrip нормализуется (whitespace + порядок ключей) — сравнение строкой запрещено, только `JsonNode` (`ObjectMapper.readTree`). Добавлен `publishedEvent_notReturnedByFindUnpublished` (закрывает мутацию M1 «findAll»). 43/43 GREEN.

**Мутации:** M3.4.5-M1/M2/M3 — все **KILLED** (4/2/3 RED соответственно). Детали — mutation-report.

**Долг `outbox-model` (P1) — закрыт.** Inventory — образец outbox-модели для order M3.5 (GAP-order-relay).

## M3.5a — order: outbox-relay инфраструктура (07.12.2026)

**Контекст:** долг `GAP-order-relay` (P1) — в order нет outbox-relay, `order.created` не публикуется. Inventory-relay готов после M3.4.5 (outbox-model A), паттерн проверен. M3.5 разделён на два подшага по правилу квоты (длинная сессия дня 24):
- **M3.5a** — инфраструктура relay в order (order **умеет** публиковать outbox).
- **M3.5b** — использование (`confirmOrder` + `CONFIRMED` + `order.created`) — следующий шаг.

**Что сделано в M3.5a (14 файлов):**

Инфра (5):
- `order-service/build.gradle.kts`: +`spring-kafka`, +`spring-kafka-test`, +`testcontainers:kafka:1.21.4`, +`systemProperty("testcontainers.pull.timeout", "600")`. WireMock (product+inventory) сохранён — Kafka добавлен, не заменяет.
- `application.properties`: +`spring.kafka.bootstrap-servers=${SPRING_KAFKA_BOOTSTRAP_SERVERS:localhost:9092}`, +`outbox.relay.enabled=true`, +`outbox.relay.delay-ms=5000`, +`outbox.relay.initial-delay-ms=0`.
- `application-test.properties`: +`outbox.relay.enabled=false` (relay в тестах не бежит сам, вызываем вручную).
- `Application.java`: +`@EnableScheduling` (для `@Scheduled` relay).
- `docker-compose.yml` order-секция: +`SPRING_KAFKA_BOOTSTRAP_SERVERS: kafka:29092`, +`kafka: condition: service_healthy` в `depends_on`.

Классы (4, копия inventory после A с заменой package):
- `OutboxService.record` — `UUID.randomUUID()`, JSON-сериализация.
- `OutboxEventTxHelper.markPublished(UUID)` — `@Transactional`, `published_at = now()`.
- `OutboxRelay.publishPending` — `findByPublishedAtIsNull...`, Kafka send, `markPublished`, FAILED-ветки нет.
- `OutboxRelayScheduler` — `@ConditionalOnProperty(matchIfMissing=true)` + `@Scheduled` (SRP, B от 06.12).

Тесты (5 новых файлов, 11 тестов):
- `AbstractKafkaIntegrationTest` — extends order `AbstractIntegrationTest` + `ConfluentKafkaContainer` singleton.
- `OutboxEventRepositoryIntegrationTest` — 3 теста (contextLoads, saveAndFindUnpublished, publishedEvent_notReturned).
- `OutboxRelayUnitTest` — 4 теста (mock repo + txHelper + KafkaTemplate).
- `OutboxRelayIntegrationTest` — 3 теста (real Postgres + `@MockitoBean KafkaTemplate`).
- `OutboxRelayKafkaIntegrationTest` — 1 тест (real Postgres + real Kafka).

**Не трогали в M3.5a (граница):** `OrderService`, `OrderTxHelper`, `OrderControllerIntegrationTest` — `confirmOrder` и переход в `CONFIRMED` — M3.5b.

**Факт:** 21/21 GREEN (10 старых + 11 новых). 3 мутации (M3.5a-M1/M2/M3) — все KILLED (4/3/2 RED). Детали — mutation-report.

**Уроки:**
- **Директория тестов не создана** — `DirectoryNotFoundException` при `WriteAllText` в `order-service/src/test/.../service/`. В order не было подпапки `service` в тестах (в inventory была). Правило: перед `WriteAllText` — `New-Item -ItemType Directory -Force`.
- **Число тестов в плане ≠ факт** — я назвал 10 новых, факт 11 (3 repo, не 2). Считать по XML-сверке, не по памяти.

**GAP-order-relay — инфраструктурная часть закрыта.** Использование — M3.5b (следующий шаг).

## M3.5b — order: `confirmOrder` + `CONFIRMED` + `order.created` (07.12.2026)

**Контекст:** ТЗ 6.2 шаг 4 — «Подтверждение». Happy path: `CREATED` → `PRODUCT_CHECKED` → `RESERVED` → **`CONFIRMED` + outbox `order.created`** → ответ клиенту `CONFIRMED` (ТЗ 375). M3.5a дал инфраструктуру relay (order умеет публиковать), M3.5b — использование.

**Решение (🟢 канон ТЗ 6.2):**
- `OrderTxHelper.confirmOrder(sagaId, orderId)` — `@Transactional`, **TX3** после `markReserved` (TX2): saga `COMPLETED` / `CONFIRM_ORDER`, order `CONFIRMED`, `outboxService.record("order.created", orderId, {orderId, status: CONFIRMED})` — **атомарно в одной транзакции** (канон outbox-паттерна ТЗ 5.6).
- `OrderService.createOrder` — после `markReserved` → `confirmOrder` → `return new OrderResponse(orderId, ORDER_CONFIRMED)`.
- +3 константы: `ORDER_CONFIRMED = "CONFIRMED"`, `SAGA_COMPLETED = "COMPLETED"`, `STEP_CONFIRM = "CONFIRM_ORDER"`.
- `OrderTxHelper` инжектит `OutboxService` (тот же package — без import).

**Почему TX2 и TX3 — разные транзакции (канон):**
- Между `markReserved` (TX2) и `confirmOrder` (TX3) HTTP-вызовов нет — но падение процесса между ними оставляет сагу в `RESERVED` (order `CREATED`). Это **не баг** — это ровно сценарий recovery D (ТЗ 6.6, M3.7): recovery-задача найдёт `RESERVED` старше 5 мин и завершит.
- Если бы `confirmOrder` был внутри TX2 (`markReserved` + `confirmOrder` в одной транзакции) — падение `confirmOrder` откатило бы `RESERVED`, и recovery-сценарий потерял бы смысл. Разделение — осознанно.

**Тест:** `OrderControllerIntegrationTest.createOrder_returns201_persistsOrderAndSagaState` обновлён: ответ `CONFIRMED`, order `CONFIRMED`, saga `COMPLETED`/`CONFIRM_ORDER`, outbox `order.created` (`hasSize(1)`, `aggregateId = orderId`, `publishedAt = null` — relay не бежит в тестах, `outbox.relay.enabled=false`). +import `OutboxEvent`/`OutboxEventRepository` + field + `outboxRepository.deleteAll()` в `@BeforeEach`.

**Факт:** 21/21 GREEN. 3 мутации (M3.5b-M1/M2/M3) — все KILLED (1/1 каждый, точечно). Детали — mutation-report.

**Урок (в errors-log):** `.Replace()` с CRLF-строкой снова не сработал на LF-файле (`OrderTxHelper` — LF). Вставка метода — через `ReadAllLines` + `Insert` по индексу. Правило «строки с CRLF для `.Replace` → использовать `ReadAllLines`» подтверждено повторно.

**ТЗ 6.2 шаг 4 — закрыт. Happy path end-to-end работает.** Следующий — M3.6 (компенсация B полностью: consumer `inventory.release.command` → `inventory.released` → `COMPENSATED`).

## Внесение детализации M3 в ТЗ (08.12.2026)

**Решение:** ТЗ дополнено подразделом 8.3.1 «Детализация вехи M3 (уточнение)» — рабочая разбивка M3 на подшаги M3.1–M3.8 с привязкой к разделам 5.x/6.x.

**Причина:** мы применяем подшаги M3 на практике (коммиты, планы, отчёты), но в ТЗ их не было. Неписаное правило → путаница в отчётах о прогрессе (08.12.2026: я отвечал «на шаге 8» в терминах своей нумерации, что не соответствовало ни одному пункту ТЗ). Принцип: **если применяем — фиксируем в ТЗ, иначе это не правило проекта.** ТЗ — «Конституция» проекта, поправки — только явным решением.

**Форма:** уточнение, не переписывание. 8.3 (M0–M7) остаётся. 8.3.1 — подраздел. При расхождении приоритет у разделов 5.x/6.x.

**Что вскрылось при проверке фактом (ТЗ 5.8):** M3.5b публикует голый payload, без конверта (messageId/correlationId/sagaId/version/timestamp). Это GAP соответствия ТЗ 5.8. Добавлен подшаг **M3.5c** (конверт) — до M3.6, чтобы новые события M3.6 сразу писались в правильном формате. Плюс ТЗ 4.3 требует `processed_messages` **в каждой БД сервиса** — у inventory её нет, включено в M3.6.

**Счёт прогресса:** впредь только по разделам/шагам ТЗ. Метки M3.x — только для коммитов и планирования, в отчётах о прогрессе — ТЗ 6.x.

## M3.5c-1 — конверт сообщения ТЗ 5.8, сторона order (08.12.2026)

**Контекст:** долг `GAP-envelope-format` — outbox-события публиковались как «голый payload», без конверта ТЗ 5.8. M3.5b публиковал `{orderId, status}` вместо `{customerId, totalAmount, items}`. GAP блокировал M3.6 (consumer'ы), 6.6 (recovery), M5 (observability).

**Решение C (🟢 канон ТЗ 5.8, с уточнением):**
- **Единый конверт** для всех outbox-событий: `messageId`, `correlationId`, `sagaId`, `orderId`, `eventType`, `version`, `timestamp`, `payload`.
- **`sagaId` — только в order-событиях** (`order.created`, `order.cancelled`). Для inventory-событий (`inventory.reserved`, `inventory.released`) поле **отсутствует** — inventory не участник саги, только исполнитель резерва; связь с сагой — через `orderId`. Уточнение ТЗ 5.8 внесено (см. ниже).
- **`aggregate_id` = `orderId`** (ТЗ 5.7: «Ключ: orderId»). В order уже так; в inventory — чинится в M3.5c-2 (сейчас `productId` — ломает партиционирование).
- **`correlationId` сквозной:** `X-Correlation-Id` header из controller (или `UUID.randomUUID()`, если не пришёл) → `OrderService` → `OrderTxHelper` → outbox. Сохраняется в `saga_state.payload` как `{reserveIds, correlationId}` — для recovery M3.7 (без миграции, payload — JSONB).

**Альтернативы (отвергнуты):**
- **A:** передавать `sagaId` в контракт `POST /inventory/reserves` — расширение ТЗ 5.4/6.4 (там этого поля нет). Отвергнуто: расширение контракта ради поля, которое inventory не использует.
- **B:** `sagaId` везде, `null` для inventory — расхождение семантики (поле есть, но всегда null). Отвергнуто: null-поле хуже отсутствия — неоднозначность.

**Структура кода (order):**
- `OutboxService.Envelope` (record) + `record(eventType, aggregateId, sagaId, correlationId, orderId, payload)`.
- `OrderTxHelper`: 4 метода с `correlationId` (`createOrderAndSaga`, `markReserved`, `markCompensating`, `confirmOrder`); `saga_state.payload` несёт `correlationId`.
- `confirmOrder`: payload `order.created` по ТЗ 5.8 (`{customerId, totalAmount, items}`); outbox `record` с конвертом.
- `OrderController`: `@RequestHeader(value="X-Correlation-Id", required=false)`, парсинг/генерация.
- `InventoryClient.reserve`: +`correlationId` параметр, `.header("X-Correlation-Id", ...)`.

**Тест:** `createOrder_returns201_..._andPublishesEnvelope` — 9 ассертов конверта + 4 payload + `INVENTORY_SERVICE.verify` с header. +`createOrder_withoutCorrelationHeader_generatesOne` — генерация при отсутствии header.

**Факт:** 22/22 GREEN. 3 мутации (M3.5c-1-M1/M2/M3) — все KILLED (1/1, точечно). Детали — mutation-report.

**GAP-envelope-format — сторона order закрыта.** Сторона inventory (конверт + `aggregate_id = orderId`) — M3.5c-2.

## Уточнения ТЗ по архитектуре: 5.7, 5.8, 7.5, 6.4 (08.12.2026)

**Принцип:** все основополагающие решения по структуре и архитектуре проекта должны быть в ТЗ. Если применяем на практике — фиксируем в ТЗ, потом код по ТЗ. Вчерашняя правка `sagaId` стояла в середине списка payload 5.8 — исправлено.

**Внесено четыре уточнения:**

1. **ТЗ 5.7 — `aggregate_id` в outbox = `orderId`** (стр. 295). Агрегат — заказ, не продукт. Kafka-ключ тоже `orderId` — события одной саги в одну партицию, порядок сохраняется. В inventory исторически `productId` — GAP, чинится в M3.5c-2.
2. **ТЗ 5.8 — payload `inventory.reserved` + порядок списка** (стр. 329–340). `inventory.reserved: {orderId, reserveIds}` — факт резерва. Уточнение `sagaId` перенесено в конец списка payload (не в середину).
3. **ТЗ 7.5 — механика `correlationId`** (стр. 527). Header `X-Correlation-Id` → controller → service → txHelper → outbox; при отсутствии — `UUID.randomUUID()`; хранение в `saga_state.payload`; recovery M3.7 продолжает трассировку.
4. **ТЗ 6.4 — структура `saga_state.payload`** (стр. 407). `{reserveIds, correlationId}` — компенсация частичного резерва + трассировка/recovery.

**Пятое уточнение (processed_messages) не потребовалось:** ТЗ 4.3 уже требует таблицу «в каждой БД сервиса», SQL есть в схемах order (стр. 222) и inventory (стр. 256). GAP — код inventory, закрывается в M3.6 (уже в таблице 8.3.1, стр. 643).

**Следующий шаг:** код M3.5c-2 (inventory) строго по обновлённому ТЗ — конверт без `sagaId`, `aggregate_id = orderId`, `X-Correlation-Id` в `StockController`, payload `inventory.reserved` по ТЗ 5.8.

## Решение C — два вида inventory-событий: батч vs per-item (08.12.2026)

**Проблема:** в коде `inventory.reserved` / `inventory.released` создавались **per-item** (`aggregate_id = productId`, payload `StockResponse`). ТЗ 5.8 (после уточнения) требует для `inventory.reserved` payload `{orderId, reserveIds}` — батч-семантику (`aggregate_id = orderId`). Один eventType — две несовместимые семантики. Плюс: в ТЗ 5.7 per-item событий не было вообще — код-первый артефакт.

**Рассмотрены варианты:**
- **A:** один `eventType` `inventory.reserved`, два вида payload (per-item и батч). **Отвергнуто:** архитектурно несостоятельно — consumer не может понять семантику без разбора payload; имя события перестаёт быть контрактом.
- **B:** убрать per-item события совсем, только батч. **Отвергнуто:** теряется domain event «остаток изменился» для single-item endpoint — это легитимная domain-сущность, не observability-костыль.
- **C (принято):** **переименовать** per-item события: `inventory.stock.reserved` / `inventory.stock.released` (`aggregate_id = productId`, payload `StockResponse`, для observability/аналитики). Батч-события остаются `inventory.reserved` / `inventory.released` (`aggregate_id = orderId`, payload `{orderId, reserveIds}` / `{reserveIds, releasedAt}`, для саги и компенсации).

**Почему C архитектурно правильнее:**
1. **Контракт = семантика.** Имя события однозначно определяет payload и aggregate. Consumer не гадает.
2. **DDD:** per-item резерв — domain event изменения остатка; батч-резерв — факт саги. Это разные события, не «одно с двумя формами».
3. **Kafka-топик — публичный контракт**, расширяется явно, не «мешком с данными».
4. **Расширяемость:** аналитика/метрики могут подписаться на `inventory.stock.*` независимо от саги.

**Изменения в ТЗ:** 5.7 (две строки в таблицу топиков + уточнение «Два вида inventory-событий»), 5.8 (payload `inventory.stock.reserved`/`released`).

**Изменения в коде (M3.5c-2):** `InventoryService` (single-item) → `inventory.stock.reserved`/`released` + `correlationId`; `ReserveBatchService`/`ReserveTxHelper` → батч `inventory.reserved` с `aggregate_id = orderId` в TX последнего item; `OutboxService` → конверт без `sagaId`; `StockController` → `X-Correlation-Id` header.

**Атомарность батч-события:** пишется в транзакции **последнего** item батча — либо все резервы + событие, либо ничего. При partial reserve (409) событие не пишется — компенсация отменит через `reserveIds` из 409-ответа.

## Решение A — `orderId` в конверте: nullable для per-item (08.12.2026)

**Проблема:** per-item события `inventory.stock.reserved` / `inventory.stock.released` не привязаны к заказу (single-item endpoint, observability). Поле `orderId` в конверте ТЗ 5.8 — что писать?

**Варианты:**
- **A (принято):** `orderId` в конверте **nullable** — значение для order-событий и батч inventory, `null` для per-item. Конверт един (7 полей).
- **B (отвергнуто):** убрать `orderId` из конверта per-item — два разных конверта (6 и 7 полей).

**Почему A:** конверт един — одна структура для consumer'ов, парсеров, эволюции. `null` в JSON — явное «не привязано к заказу», не двусмысленность. B плодит два контракта — хуже для поддержки.

**Изменение в ТЗ:** 5.8 — уточнение `orderId` (стр. 352).

## M3.5c-2 — конверт ТЗ 5.8, сторона inventory (09.12.2026)

**Контекст:** вторая треть GAP-envelope-format. Разведка вскрыла: (а) `ReserveBatchService` (путь саги) **не писал outbox вообще** — `inventory.reserved` для батча отсутствовал; (б) per-item события `inventory.reserved`/`released` создавались с `aggregate_id = productId` и payload `StockResponse` — смешение семантик с батч-событием (решение C, 08.12); (в) `StockController` не принимал `X-Correlation-Id`.

**Решение (🟢 канон ТЗ 5.7/5.8, решения C и A):**
- **Два вида inventory-событий** (C): батч `inventory.reserved` (`aggregate_id = orderId`, payload `{orderId, reserveIds}`, для саги) vs per-item `inventory.stock.reserved`/`released` (`aggregate_id = productId`, payload `StockResponse`, для observability).
- **Конверт без `sagaId`** (7 полей): `messageId`, `correlationId`, `orderId`, `eventType`, `version`, `timestamp`, `payload`. `orderId = null` для per-item (решение A).
- **`X-Correlation-Id`** на `POST /inventory/reserve`, `/reserves`, `/release` — `parseCorrelationId` (парсинг/генерация).
- **Атомарность батч-события (C):** `ReserveBatchService` — per-item TX (partial reserve), затем `recordBatchReserved` в отдельной TX; при `RuntimeException` от outbox — `compensateRelease` всех накопленных `reserveIds` (release inventory + reserve.status = RELEASED). Откат батча внутри inventory, без внешней компенсации.

**Структура кода:**
- `OutboxService`: `Envelope` (7 полей, без `sagaId`), `record(eventType, aggregateId, correlationId, orderId, payload)`.
- `InventoryService`: per-item → `inventory.stock.reserved`/`released`, `correlationId`, `orderId = null`.
- `ReserveTxHelper`: `+correlationId`, `+recordBatchReserved` (батч, `aggregate_id = orderId`), `+compensateRelease` (C).
- `ReserveBatchService`: `+correlationId`, батч-событие после цикла + компенсация C в try/catch.
- `StockController`: `X-Correlation-Id` ×3 + `parseCorrelationId`.

**Тесты:** `OutboxIntegrationTest` — 5 тестов (per-item `inventory.stock.*` + envelope + `orderId = null`; батч `inventory.reserved` + `aggregateId = orderId` + `reserveIds`; без header → сгенерирован). `InventoryServiceTest` — переписан под новые сигнатуры (`reserve(productId, qty, correlationId)`, `EVENT_STOCK_*`, `isNull()` для orderId). Relay-тесты и `ReserveBatchIntegrationTest`/`StockControllerIntegrationTest` — без изменений (не зависят от envelope).

**Факт:** 45/45 GREEN. 4 мутации (M3.5c-2-M1/M2/M3/M4) — все KILLED. Детали — mutation-report.

**GAP-envelope-format — закрыт полностью** (order M3.5c-1 + inventory M3.5c-2).

## M3.6 — компенсация B полностью: release.command → released → COMPENSATED (10.12.2026)

**Контекст:** третья треть. До этого order при 409 делал `markCompensating` и **всё** — резервы в inventory оставались `ACTIVE`, цепочки отмены не было. ТЗ 6.4 шаги 4–6 не выполнены.

**Решение (🟢 канон ТЗ 6.4, 4.3, 5.8):**
- **order `markCompensating`** пишет outbox `inventory.release.command` (`aggregate_id = orderId`, `sagaId`, `correlationId`, payload `{reserveIds, reason: saga_compensation}`) — атомарно с saga payload (ТЗ 6.4 шаг 4).
- **inventory `ReleaseCommandConsumer`** (`@KafkaListener` на `inventory.release.command`, group `inventory-service`) → `ReleaseCommandHandler` (`@Transactional`): идемпотентность через `processed_messages` (`existsById` → skip), отмена резервов (`inventoryRepository.release` + `reserve.status = RELEASED`), outbox `inventory.released` (payload `{reserveIds, releasedAt}`, `aggregate_id = orderId`). ТЗ 6.4 шаг 5.
- **order `InventoryReleasedConsumer`** (`@KafkaListener` на `inventory.released`, group `order-service`) → `InventoryReleasedHandler`: идемпотентность `processed_messages`, `markCompensated` (saga `COMPENSATED`, order `CANCELLED`, outbox `order.cancelled` с payload `{reason: inventory_unavailable}`). ТЗ 6.4 шаг 6.
- **`processed_messages` в inventory** — таблицы не было (GAP ТЗ 5.4), миграция V6.
- **`ProcessedMessage` entity + repository** — в обоих сервисах (в order таблица была с V1, entity не было).
- **`@EnableKafka`** в обоих `Application`, consumer-properties в обоих `application.properties` (`key/value-deserializer = StringDeserializer`, `auto-offset-reset = earliest`, `group-id`).
- **`spring.kafka.listener.auto-startup=false`** в `application-test.properties` — listener'ы в тестах не стартуют, handler вызывается напрямую (изоляция от docker Kafka).

**Идемпотентность:** at-least-once (ТЗ 4.3) → повторная доставка `messageId` проверяется через `processed_messages`, handler возвращает без побочных эффектов. `processed_messages` пишется в той же транзакции, что и бизнес-изменение.

**Тесты:** order +2 (`OrderReserveCompensationIntegrationTest` — assert outbox `release.command`; `InventoryReleasedHandlerIntegrationTest` — `COMPENSATED`+`CANCELLED`+`order.cancelled`, идемпотентность), inventory +2 (`ReleaseCommandHandlerIntegrationTest` — release+released+processed, идемпотентность). Итого 71.

**Мутации:** T3-M1…M4b — все **KILLED** (5 фактов). Детали — mutation-report.

**ТЗ 6.4 шаги 4–6 — закрыты. Компенсация B — полная.** `GAP-inv-consumer` (P1) — закрыт.

## M3.7 — recovery D: stale RESERVED sagas (11.12.2026)

**Контекст:** ТЗ 6.6 — order упал между `markReserved` (TX2) и `confirmOrder` (TX3), сага зависла в `RESERVED`. Без recovery она висит вечно: order `CREATED`, резервы `ACTIVE`, клиент не получил ответ. Recovery-задача (ТЗ 6.6 шаг 4) находит `RESERVED` старше 5 мин и завершает.

**Решение (🟢 канон ТЗ 6.6):**
- `SagaStateRepository.findByStatusAndUpdatedAtBefore(status, cutoff)` — поиск зависших.
- **`RecoveryHandler.recoverStale()`** — логика: `cutoff = now() - thresholdMinutes` (по умолчанию 5), `findByStatusAndUpdatedAtBefore("RESERVED", cutoff)`, для каждой саги — `txHelper.confirmOrder(sagaId, orderId, correlationId)`. Ошибка одной саги логируется и **не обрывает** остальные.
- **`correlationId`** — из `saga.payload` (сохранён в `markReserved` M3.5c-1), fallback — `UUID.randomUUID()` (не теряем трассировку при кривом payload).
- **`RecoveryScheduler`** — `@ConditionalOnProperty(recovery.enabled, matchIfMissing=true)` + `@Scheduled(initialDelay=60s, fixedDelay=60s)`. SRP: логика отделена от расписания (паттерн `OutboxRelay`/`OutboxRelayScheduler`).
- **Config:** `recovery.enabled`, `recovery.delay-ms=60000`, `recovery.initial-delay-ms=60000`, `recovery.threshold-minutes=5`. В тестах — `recovery.enabled=false` (scheduler не стартует, handler вызывается напрямую).

**Почему `confirmOrder`, а не `markCompensated`:** ТЗ 6.6 шаг 4 — «завершает: orders: CONFIRMED, saga: COMPLETED». Recovery **завершает успехом** (резерв уже сделан, товар есть), а не компенсирует. Компенсация была бы бессмысленной тратой: отменить резерв и отменить заказ — то же, что сказать клиенту «нет товара» после того, как он был.

**Идемпотентность (ТЗ 6.6, «требование к recovery: идемпотентность»):** после `confirmOrder` сага `COMPLETED` → `findByStatusAndUpdatedAtBefore("RESERVED", ...)` её больше не находит. Повторный тик — no-op. Тест `recoverStale_isIdempotent`.

**Тесты:** 3 в `RecoveryHandlerIntegrationTest` — stale saga (6 мин) → COMPLETED+CONFIRMED+outbox `order.created`; fresh (1 мин) — не трогается; повторный вызов — no-op. `updated_at` состаривается через `JdbcTemplate` (native UPDATE) — `@PreUpdate` Hibernate перезаписал бы при save.

**Мутации:** T4-M1/M2/M3 — все **KILLED** (1/2/2 RED). Детали — mutation-report.

**ТЗ 6.6 — закрыт. Recovery D — полная. Компенсации: A ✅, B ✅, D ✅. Остался C (M3.8).**

## Решения M3.8: retry 2× и timeout через HTTP client (11.12.2026)

**Контекст:** подготовка M3.8 (Resilience4j, ТЗ 6.5/6.8). При разведке вскрыты две двусмысленности в ТЗ.

**Решение 1 — retry 2× (+1 original = 3 попытки), канон 6.8.**
- ТЗ 6.5 говорил «Retry 3×», ТЗ 6.8 — «2×, backoff 100/200ms». Расхождение.
- Канон — **6.8** (спецификация с точными числами). «3×» из 6.5 трактуется как total attempts (2 retry + original). Формулировка 6.5 исправлена: «2× (+1 original = 3 попытки)».
- Почему меньше retry — лучше: при outage 2 retry амплифицируют меньше, CB (50%/10) триггерится быстрее → быстрый отказ → COMPENSATING. Для саги правильно быстро компенсировать, а не долбить упавший сервис. POST reserve ретраится законно только благодаря `ON CONFLICT DO NOTHING` (ТЗ 5.4) — каждый лишний retry = лишний риск дубля при сбое между БД и ответом.

**Решение 2 — timeout через HTTP client, не Resilience4j TimeLimiter.**
- Resilience4j `TimeLimiter` **не работает с sync-методами** — только с `CompletableFuture`/`CompletionStage`. Наш оркестратор — sync `RestClient` (решение M3.3: «HTTP/1.1 для sync REST»).
- Программные декораторы с `TimeLimiter` создавали бы новый поток на каждый вызов (`CompletableFuture.supplyAsync`) → thread-pool explosion, потеря MDC/correlationId, лишняя сложность. Архитектурно неверно.
- Async-переписывание ломает `OrderService`/`InventoryClient`/`ProductClient`. Противоречит M3.3.
- **Решение:** timeout — `ClientHttpRequestFactory.setReadTimeout` (канон Spring для sync REST). Resilience4j — `Retry` + `CircuitBreaker` (два из трёх механизмов). ТЗ 6.8 дополнено абзацем-уточнением.

**Правки ТЗ:** 6.5 (формулировка retry), 6.8 (абзац о timeout). Обе — уточнения, не отмена. Заголовок «(Resilience4j)» в 6.8 относится к retry/CB.

**Следующий шаг:** 🏗️ M3.8 — зависимости (`spring-boot-starter-aop`, `resilience4j-spring-boot3`), конфиг, `@Retry`/`@CircuitBreaker` на клиентах, HTTP timeout, обработка в `OrderService` (`CallNotPermittedException`/timeout → `markCompensating` → 503), тест сценария 6.5.

## M3.8 — Resilience4j: retry, circuit breaker, timeout (12.12.2026)

**Контекст:** ТЗ 6.5 (компенсация C — inventory timeout) + 6.8 (timeout/retry/CB). До этого `OrderService` ловил только `PartialReserveException`; timeout/CB/retry-exhausted не обрабатывались → зависание или 500. Цепочка `release.command` → `released` → `COMPENSATED` уже работала (M3.6), не хватало триггера.

**Решение (🟢 канон ТЗ 6.5/6.8, уточнения 11.12):**
- **Зависимости:** `spring-boot-starter-aop`, `resilience4j-spring-boot3:2.2.0`.
- **Retry (Resilience4j):** `productClient` 2×/100ms, `inventoryClient` 2×/200ms (2 retry + 1 original = 3 попытки). `ignore-exceptions`: `ProductNotFoundException`, `PartialReserveException` — бизнес-ошибки не ретраятся.
- **CircuitBreaker (Resilience4j):** `productClient`/`inventoryClient` — sliding-window 10, failure-rate 50%, open 10s.
- **Timeout (HTTP client, не TimeLimiter):** `SimpleClientHttpRequestFactory.setConnectTimeout/setReadTimeout` — product 1s, inventory 2s. Причина — в decisions 11.12: `TimeLimiter` не поддерживает sync.
- **Fallback пробрасывает бизнес-исключения** (`ProductNotFoundException`, `PartialReserveException`), оборачивает только технические в `ProductUnavailableException`/`InventoryUnavailableException`. Без этого fallback съедал 404/409 → 503 — регресс, пойман тестами (3 RED).
- **`OrderService`:** `catch (ProductNotFoundException | ProductUnavailableException)` → `markFailed` → 422/503; `catch (PartialReserveException)` → `markCompensating` (с reserveIds); `catch (InventoryUnavailableException)` → `markCompensating` (пустой reserveIds) → 503.
- **`GlobalExceptionHandler`:** `ProductUnavailableException`/`InventoryUnavailableException` → 503 `*_unavailable`.

**Тест сценария 6.5:** WireMock `withFixedDelay(3500)` > timeout 2s → timeout → retry (2 вызова) → fallback → `InventoryUnavailableException` → `markCompensating` → outbox `release.command` (payload `{reserveIds:[], reason: saga_compensation}`) → 503. `INVENTORY_SERVICE.verify(2, ...)` — подтверждает retry.

**Мутации:** T5-M1 (`@Retry` off), T5-M2 (fallback без rethrow), T5-M3 (timeout 30s) — все **KILLED** (1/2/1 RED). Детали — mutation-report.

**ТЗ 6.5 закрыт. Все 4 компенсации (A/B/C/D) покрыты. Критерий закрытия M3 (ТЗ 8.3: «4×4, все 4 сценария компенсации») — выполнен.** Веха M3 закрыта.

## M4 — notification-service: Kafka consumer + port/adapter (15.12.2026)

**Контекст:** ТЗ 5.5 — «БД нет. Потребляет order.created и order.cancelled, логирует/отправляет. Дубли допустимы». ТЗ 6.2 шаг 5 — уведомление. До M4 notification — пустой скелет (`build.gradle.kts` без зависимостей).

**Решение (🟢 канон ТЗ 5.5):**
- **Зависимости:** `spring-boot-starter`, `spring-boot-starter-actuator`, `spring-kafka`; тесты — `spring-kafka-test`, `testcontainers:kafka`.
- **`NotificationConsumer`:** `@KafkaListener(topics = {"order.created", "order.cancelled"}, groupId = "notification-service")` — один listener на два топика (ТЗ 5.7). Дедупликации нет — дубли допустимы (ТЗ 6.7).
- **`OrderNotificationHandler`:** парсит конверт ТЗ 5.8, строит `NotificationEvent` (eventType, orderId, correlationId, data), делегирует `sender.send(event)`. Неизвестный eventType — `return` (не отправляет, не падает).
- **Порт/адаптер (архитектурный апгрейд):** прямой `log.info` в handler → **порт** `NotificationSender` (интерфейс, один метод `send`) + **адаптер** `LoggingNotificationSender` (логирует). Причины: (1) тестируемость — mock sender + `ArgumentCaptor` вместо хрупкого лог-парсинга; (2) мутабельность — 3 мутации ловят бизнес-поля; (3) OCP/DIP — post-MVP канал (email, webhook) = новый класс, handler не тронут. ТЗ 5.5 «логирует/отправляет» — две ответственности, разделены (SRP).
- **`NotificationEvent`** (record) — чистая модель события, не привязана к JSON-конверту или транспорту.
- **`@EnableKafka`** в `Application`, consumer-properties в `application.properties` (StringDeserializer, earliest, group-id).
- **Docker:** notification-секция + `SPRING_KAFKA_BOOTSTRAP_SERVERS: kafka:29092` + `depends_on: kafka: service_healthy`.

**Тесты:** 3 unit (`OrderNotificationHandlerTest` — mock sender: created → customerId+total, cancelled → reason, unknown → не отправляет) + 1 Kafka end-to-end (`NotificationConsumerKafkaIntegrationTest` — `KafkaTemplate.send` → `verify(sender, timeout(15000))`). Итого 4.

**Мутации:** T6-M1 (`sender.send` off), T6-M2 (`customerId` не заполнен), T6-M3 (`eventType` перепутан) — все **KILLED** (3/2/3 RED). Детали — mutation-report.

**Уроки:** (1) BOM от `Set-Content -Encoding UTF8` (PS 5.1) — 3 файла не компилировались (`illegal character: '\ufeff'`); для source — только `WriteAllText(..., UTF8Encoding($false))`. (2) `@InjectMocks` не инжектит не-mock зависимость (`ObjectMapper` = null → NPE) — `@BeforeEach` с явным `new OrderNotificationHandler(sender, new ObjectMapper())`.

**M4 закрыта: 5/5 GREEN (3 unit handler + 1 Kafka + 1 metrics), 4 мутации KILLED (T6-M1..M4).**

## M4 — метрика `notifications_sent_total` (15.12.2026)

**GAP:** ТЗ 8.3 M4 перечисляет «метрика» как часть вехи; на момент закрытия M4 бизнес-метрики не было. ТЗ 7.5 перечисляет метрики, но notification-специфичной среди них нет (только `kafka_consumer_lag` — общая, M5).

**Решение (🟢 best practice — бизнес-метрика в сервисном слое):**
- **`NotificationMetrics`** (`@Component`) — инкапсулирует `Counter`, инжектит `MeterRegistry`. Метод `recordSent(eventType)` → `Counter.builder("notifications_sent_total").tag("event_type", eventType).register(registry).increment()`.
- **Вызов — в `OrderNotificationHandler`** после `sender.send(event)`, **не** в `LoggingNotificationSender` (адаптер — инфраструктура).
- **Низкая кардинальность:** тег только `event_type` (2 значения: `order.created`, `order.cancelled`). **Не** тегировать `orderId`/`correlationId`/`customerId` (UUID = безграничная кардинальность → Prometheus деградирует).

**Почему не в адаптере (`LoggingNotificationSender`):**
1. **SRP** — адаптер делает лог, метрика была бы второй ответственностью.
2. **OCP** — новый транспорт (email post-MVP) → дублировать метрику в каждом адаптере. Метрика в handler — одна, транспорт любой.
3. **Слой** — бизнес-метрика (сколько уведомлений отправлено) — application/domain слой, не инфраструктура.
4. **Тестируемость** — `SimpleMeterRegistry` в unit-тесте, mock в handler-тесте (verify `recordSent`).

**ТЗ 7.5** — дополнено строкой `notifications_sent_total{event_type}` (бизнес-метрика). **ТЗ 8.3 M4** — «метрика» закрыта.

**Факт:** 5/5 GREEN, мутация T6-M4 (`recordSent` убран) — KILLED (2/2).

## M5a-1 — correlationId в MDC + JSON-логи ECS (17.12.2026)

**Контекст:** ТЗ 7.5 — «Correlation ID: X-Correlation-Id → MDC → логи → Kafka → HTTP», логи JSON в stdout → Loki → Grafana, поля: timestamp, level, service, correlationId, message. До M5a-1: correlationId передавался в конверте/HTTP, но **MDC не было**, JSON-логов не было — correlationId в логах не отслеживался.

**Решение (🟢 канон ТЗ 7.5):**
- **`CorrelationIdFilter`** (`OncePerRequestFilter`, `@Order(Ordered.HIGHEST_PRECEDENCE)`) — во всех 4 сервисах: читает `X-Correlation-Id` header, кладёт в MDC `correlationId`; если header нет — генерирует UUID. `MDC.remove` в `finally` — обязательно (утечка MDC между запросами — баг, ловится тестом `clearsMdcInFinally_evenIfChainThrows`). `HIGHEST_PRECEDENCE` — первым в цепочке, чтобы все последующие логи имели correlationId.
- **JSON-логи — встроенный Spring Boot 3.5:** `logging.structured.format.console=ecs` (одна строка в `application.properties` ×4). **ECS** = Elastic Common Schema — стандарт полей JSON (Elastic). MDC-поле `correlationId` попадает в JSON автоматически. **Отвергнут** `logstash-logback-encoder` (сторонняя зависимость, не нужна при встроенном), ручной `logback-spring.xml` (лишний код).
- **Фильтр на 4 сервисах** (order, inventory, product, notification) — единообразие; product получил correlationId впервые (M5a-2 — сквозная передача, отдельный подшаг).

**Тесты:** `CorrelationIdFilterTest` (order, 3 теста: withHeader → MDC, withoutHeader → generated UUID, clearsMdcInFinally при исключении). Прогон: order 31, inventory 47, product 18, notification 5 — **101 GREEN**.

**Мутации:** T7-M1 (`MDC.put` off), T7-M2 (`MDC.remove` off, утечка) — все **KILLED** (2/2, 3/3). Детали — mutation-report.

**Не сделано (M5a-2/M5a-3, следующие подшаги):** product в сквозную цепочку (`ProductClient` + `OrderService` + product-service — приём correlationId), контроллеры читают из MDC (сейчас парсят header дублированно), notification MDC из конверта Kafka (не HTTP).

**M5a-1 закрыт: 101/101 GREEN, 2 мутации KILLED.**

## M5a-2 — product в сквозную цепочку + контроллеры из MDC (19.12.2026)

**Контекст:** после M5a-1 фильтр кладёт `correlationId` в MDC на всех 4 сервисах. Но: (а) `ProductClient` не передавал header → product-service получал запрос без correlationId (фильтр генерировал новый UUID → цепочка рвалась); (б) контроллеры дублировали парсинг header (`OrderController` inline, `StockController.parseCorrelationId` ×3) — при том что фильтр уже положил в MDC.

**Решение (🟢 канон ТЗ 7.5 — единый источник correlationId):**
- **`ProductClient.getProduct`** — читает `MDC.get("correlationId")`, шлёт `.headers(h -> if (correlationId != null) h.set("X-Correlation-Id", correlationId))`. Синхронный вызов — тот же поток, MDC thread-local работает.
- **`OrderController`** — `UUID.fromString(MDC.get("correlationId"))` вместо `@RequestHeader` + ручной парсинг/generation. Фильтр — единственный источник.
- **`StockController`** — то же ×3 (`reserve`, `reserveBatch`, `release`), `parseCorrelationId` удалён.
- **`OrderControllerIntegrationTest`** — +`PRODUCT_SERVICE.verify(getRequestedFor(...).withHeader("X-Correlation-Id", ...))` — проверка сквозной цепочки order→product.

**Почему MDC, а не `@RequestHeader` в контроллере:** фильтр — единственный источник (SRP); дублирование парсинга → два места правки; контроллер занят бизнесом, не correlationId.

**Тесты:** order 31 (без изменений — существующие + verify), inventory 47 (без изменений). Прогон: 78 GREEN.

**Мутации:** T8-M1 (`ProductClient` не шлёт header) — KILLED (1/1); T8-M2 (`OrderController` `MDC.get` → null) — KILLED (2/2). Детали — mutation-report.

**Не сделано (M5a-3):** notification MDC из конверта Kafka (не HTTP — фильтр не участвует, надо ставить MDC в consumer/handler из конверта).

**M5a-2 закрыт: 78/78 GREEN, 2 мутации KILLED.**

## M5a-3 — notification MDC из конверта Kafka (19.12.2026)

**Контекст:** после M5a-1 фильтр кладёт `correlationId` в MDC на 4 сервисах. Но notification получает события из Kafka (не HTTP) — фильтр не участвует. До M5a-3 `OrderNotificationHandler.handle()` извлекал `correlationId` из конверта и клал в `NotificationEvent` (DTO), но **не в MDC** — логи sender/metrics шли без correlationId, цепочка рвалась на Kafka-ветке.

**Решение (🟢 канон ТЗ 7.5 — единый источник correlationId):**
- **`OrderNotificationHandler.handle()`** — `MDC.put("correlationId", correlationId)` сразу после `envelope.get("correlationId").asText()`, cleanup `MDC.remove("correlationId")` в `finally`. MDC ставит handler, не consumer — конверт парсится один раз (handler — единственный парсер, SRP).
- **Cleanup в finally обязателен** (канон M5a-1, утечка thread-local между сообщениями Kafka) — при исключении или unknown eventType MDC всё равно очищается.
- **Фильтр не участвует** — Kafka-ветка, не HTTP.

**Тест:** `OrderNotificationHandlerTest.handle_setsMdcDuringSend_andClearsAfter()` — `doAnswer` захватывает `MDC.get("correlationId")` в момент `sender.send(...)` (`= "2222..."` из конверта) + `assertThat(MDC.get("correlationId")).isNull()` после `handle`. Две проверки в одном тесте — одна логика (MDC живёт ровно на время обработки).

**Мутации:** T9-M1 (`MDC.put` убран) — KILLED (1/1); T9-M2 (`MDC.remove` убран) — KILLED (1/1). Детали — mutation-report.

**M5a-3 закрыт: 102/102 GREEN, 2 мутации KILLED.**

## M5b-1 — saga_state_count{status} + outbox_unpublished_count (20.12.2026)

**Контекст:** ТЗ 7.5 — gauge `saga_state_count{status}` («Зависшие саги») и `outbox_unpublished_count` («Застрявший поллер»). До M5b-1 — ни одного `MeterRegistry` в order/inventory; `SagaState.status` — `String(32)` без типа (7 констант в `OrderTxHelper` + дубль `STATUS_RESERVED` в `RecoveryHandler` + CHECK в V1__init.sql), `countByStatus`/`countByPublishedAtIsNull` в репозиториях отсутствуют.

**Решение (🟢 канон ТЗ 7.5):**
- **C — `SagaStatus` enum в domain** (`STARTED, PRODUCT_CHECKED, RESERVED, COMPLETED, COMPENSATING, COMPENSATED, FAILED`), `@Enumerated(EnumType.STRING)` — имена enum = БД-значения (CHECK в V1__init.sql совпадает, миграция не нужна). `SagaStateRepository.findByStatusAndUpdatedAtBefore(SagaStatus, …)` + `countByStatus(SagaStatus)`. `OrderTxHelper` — 7 `SAGA_*` констант удалены → `SagaStatus.*`; `RecoveryHandler` — `STATUS_RESERVED` удалён → `SagaStatus.RESERVED`. Тесты (7 файлов, 12 литералов) → `SagaStatus.*`. Архитектурно правильно (ценность 3): типобезопасность + `SagaStatus.values()` как единый источник для gauge, дублирование 7 строк исчезает.
- **`SagaMetrics` (order)** — `@Component`, `MeterRegistry` + `SagaStateRepository` в конструкторе, `@PostConstruct` → цикл по `SagaStatus.values()` → `Gauge.builder("saga_state_count", repository, r -> (double) r.countByStatus(status)).description(...).tag("status", status.name()).register(registry)`. Тег `status` — все 7 (низкая кардинальность; «Зависшие» — назначение, не фильтр).
- **`OutboxMetrics` (order + inventory)** — `@Component`, `@PostConstruct` → `Gauge.builder("outbox_unpublished_count", repository, r -> (double) r.countByPublishedAtIsNull())` без тегов (Prometheus добавит `instance`/`job`). `OutboxEventRepository` ×2 + `countByPublishedAtIsNull`.
- **`micrometer-registry-prometheus` + `management.endpoints...prometheus`** — не трогали (M5c-1, инфраструктура scrape). M5b-1 — логика метрик в существующем `MeterRegistry` (Spring Boot Actuator autoconfig).

**Тесты:** `SagaMetricsTest` (order, 2: все 7 gauge + значения, gauge «живой» на каждый scrape); `OutboxMetricsTest` (order ×2, inventory ×2: gauge + значение, gauge «живой»). `SimpleMeterRegistry` + mock репозитория + `register()` вручную (эталон `NotificationMetricsTest`). Прогон: order 35, inventory 49 — **108 GREEN**.

**Мутации:** T10-M1 (`.tag("status")` убран) — KILLED (2/2); T10-M2 (`COMPENSATING` пропущен в цикле) — KILLED (1/1); T10-M3 (order `.register` → `;`) — KILLED (2/2); T10-M4 (inventory `.register` → `;`) — KILLED (2/2). Детали — mutation-report.

**Не сделано:** `micrometer-registry-prometheus` + `management.endpoints...prometheus` (M5c-1); `saga_compensations_total{reason}` (M5b-2).

**M5b-1 закрыт: 108/108 GREEN, 4 мутации KILLED.**

## M5b-2 — saga_compensations_total{reason} (21.12.2026)

**Контекст:** ТЗ 7.5 — counter `saga_compensations_total{reason}` (бизнес-метрика). Компенсации в `OrderService`: два `catch` — `PartialReserveException` (частичный резерв, компенсация B) и `InventoryUnavailableException` (inventory недоступен, компенсация C). В payload outbox `reason` фиксированный (`saga_compensation`) — контракт не меняли.

**Решение (🟢 канон ТЗ 7.5):**
- **Значения тега `reason`:** `partial_reserve` (B), `inventory_unavailable` (C) — по исключениям, низкая кардинальность, распределение видно на дашборде.
- **`SagaCompensationMetrics` (order)** — `@Component`, `MeterRegistry` в конструкторе, `recordCompensation(String reason)` → `Counter.builder("saga_compensations_total").description(...).tag("reason", reason).register(registry).increment()`. Эталон — `NotificationMetrics`.
- **Инкремент — в `OrderService`**, в двух `catch`: после `markCompensating`, перед `throw`. Если TX `markCompensating` упадёт — метрика не соврёт (компенсация не записана); если успешен — метрика честно фиксирует запуск компенсации. `OrderTxHelper.markCompensating` не трогали (payload outbox — контракт).
- **Тесты:** `SagaCompensationMetricsTest` (SimpleMeterRegistry, 2 reason + повторный инкремент); `OrderServiceTest` (mock `OrderTxHelper`/`ProductClient`/`InventoryClient`/`SagaCompensationMetrics`, 3 сценария: partial_reserve, inventory_unavailable, happy path — `never()`).

**Мутации:** T11-M1 (`.tag("reason")` убран) — KILLED (1/1); T11-M2 (`.increment()` → `;`) — KILLED (1/1); T11-M3 (`partial_reserve` вызов убран) — KILLED (1/1); T11-M4 (`inventory_unavailable` вызов убран) — KILLED (1/1). Детали — mutation-report.

**M5b-2 закрыт: 112/112 GREEN, 4 мутации KILLED.**

## M5c-1 — Prometheus scrape + /actuator/prometheus (22.12.2026)

**Контекст:** ТЗ 7.5 — Micrometer + Prometheus + Grafana. До M5c-1: метрики в сервисах есть (`saga_state_count`, `outbox_unpublished_count`, `saga_compensations_total`, `notifications_sent_total`), но **никто их не собирает** — ни `micrometer-registry-prometheus` в зависимостях, ни Prometheus в docker-compose, ни `/actuator/prometheus` в exposure.

**Решение (🟢 канон ТЗ 7.5):**
- **`micrometer-registry-prometheus`** — root `build.gradle.kts`, `subprojects` (рядом с web + actuator) — всем 4 сервисам сразу, единообразие.
- **`management.endpoints.web.exposure.include=health,info,prometheus`** ×4 — endpoint `/actuator/prometheus` экспонирован.
- **`prometheus.yml`** (root) — 4 job'а: `product-service:8081`, `order-service:8082`, `inventory-service:8083`, `notification-service:8084`; `metrics_path: /actuator/prometheus`; `scrape_interval: 15s`. Имена — по сервисам docker-compose (DNS внутри сети), не localhost.
- **`docker-compose.yml`** — сервис `prometheus` (`prom/prometheus:v2.55.0`, порт 9090, volume `prometheus-data`, монтирование `./prometheus.yml:/etc/prometheus/prometheus.yml:ro`, command `--config.file` + `--storage.tsdb.path`). Без healthcheck (не зависит от других сервисов; targets UP по мере старта). Фиксированная версия образа — не `latest` (воспроизводимость).

**Runtime verify (факт 22.12.2026):**
- `docker compose build order-service` (391s — первый, всё с нуля; multi-stage: `./gradlew :order-service:bootJar` внутри образа с новой зависимостью) → `build product-service inventory-service notification-service` (230s, кэш слоёв + параллельный bake)
- `docker compose up -d order-service prometheus` → `up -d product inventory notification`
- `curl localhost:8082/actuator/prometheus` → **200 OK**, 68933 bytes: `saga_state_count{status="..."}` ×7 (все `SagaStatus.values()`), `outbox_unpublished_count 0.0`; `saga_compensations_total` отсутствует — норма (counter появляется при первом инкременте)
- `curl localhost:9090/api/v1/targets` → **4/4 UP**: product, order, inventory, notification
- `docker compose ps` → 4 сервиса `Up (healthy)` + prometheus `Up` (порт 9090)

**Не сделано:** Grafana dashboard (M5c-2), Loki (M5c-3), E2E критерии O1–O5 (M5d).

**M5c-1 закрыт: 4/4 targets UP, M5 — 6/8.**

## M5c-2 — Grafana dashboard (22.12.2026)

**Контекст:** ТЗ 7.5 — «Grafana: один дашборд». До M5c-2: Prometheus собирает метрики 4 сервисов (M5c-1, 4/4 targets UP), но визуализации нет. GAP ТЗ: `kafka_consumer_lag` из ТЗ 7.5 — реальное имя в Micrometer+Kafka `kafka_consumer_fetch_manager_records_lag_max` (обнаружено фактом).

**Решение (🟢 канон ТЗ 7.5 + правило 12 — ТЗ до кода):**
- **Правка ТЗ 7.5 (GAP):** строка 536 и O5 (строка 816) — `kafka_consumer_lag` → `kafka_consumer_fetch_manager_records_lag_max`. ТЗ консистентно (метрика + критерий M5d ссылаются на одно имя).
- **Grafana 11.4.0** (фиксированная версия, не latest) в docker-compose: порт 3000, volume `grafana-data`, `depends_on: prometheus`. Аутентификация: `GF_AUTH_ANONYMOUS_ENABLED=true` + `GF_AUTH_ANONYMOUS_ORG_ROLE=Viewer` — для демо (ТЗ P3: «auth — post-MVP, осознанно»).
- **Provisioning as code** (в git, воспроизводимо):
  - `grafana/provisioning/datasources/prometheus.yml` — datasource Prometheus → `http://prometheus:9090`, `isDefault: true`
  - `grafana/provisioning/dashboards/dashboard.yml` — provider, path `/var/lib/grafana/dashboards`
  - `grafana/dashboards/order-saga.json` — дашборд `order-saga-overview` (uid), 6 панелей
- **Состав дашборда (6 панелей, по ТЗ 7.5):**
  1. Sagas by status — `saga_state_count` (7 статусов через `{{status}}`)
  2. Outbox unpublished — `outbox_unpublished_count` (stat)
  3. Compensations — `sum by (reason) (increase(saga_compensations_total[5m]))`
  4. Notifications sent — `sum by (event_type) (increase(notifications_sent_total[5m]))`
  5. Kafka consumer lag (max) — `kafka_consumer_fetch_manager_records_lag_max`
  6. Circuit breaker state — `resilience4j_circuitbreaker_state`
- **Панели 3 и 4 — «No data» до демо-сценария** (counter появляется при первом инкременте) — это норма, по O3/O1 демо заполнится.

**Runtime verify (факт 22.12.2026):**
- `docker compose up -d grafana` → container Started (image 647MB pulled)
- `curl localhost:3000/api/health` → **200 OK** (`{"database":"ok","version":"11.4.0"}`)
- `curl localhost:3000/api/datasources` → **Prometheus, type=prometheus, url=http://prometheus:9090, isDefault=true**
- `curl localhost:3000/api/dashboards/uid/order-saga-overview` → **title=Order Saga — Overview, panels=6** (все 6 с корректными expr)
- Визуальный UI — `http://localhost:3000/d/order-saga-overview` (демо O1)

**Не сделано:** Loki (M5c-3), E2E критерии O1–O5 (M5d).

**M5c-2 закрыт: Grafana + dashboard provisioned, 6 панелей, M5 — 7/8.**

## M5c-3a — MDC в Kafka-хендлерах order + inventory (23.12.2026)

**Контекст:** подшаг M5c-3 (Loki), GAP O2. ТЗ 7.5 / O2: «поиск по correlationId в Loki возвращает все логи саги end-to-end». Факт разведки (23.12): в логах Kafka-ветки order и inventory `correlationId` отсутствовал — `CorrelationIdFilter` HTTP-only, Kafka-консьюмеры не ставили MDC. Уведомления (notification) уже были покрыты M5a-3 (`OrderNotificationHandler`), order и inventory — нет.

**Решение (🟢 канон M5a-3, ТЗ 7.5):**
- **`InventoryReleasedHandler.handle()`** (order) — `MDC.put("correlationId", correlationId.toString())` сразу после `UUID.fromString(envelope.get("correlationId").asText())`, `MDC.remove("correlationId")` в новом `finally`. UUID → `.toString()` (ключ MDC — String).
- **`ReleaseCommandHandler.handle()`** (inventory) — то же; `@Transactional` на методе, `finally` срабатывает после коммита, MDC очищается.
- **Handler, не consumer** — конверт парсится один раз (SRP), как в M5a-3.
- **Ключ MDC `"correlationId"`** — консистентно с фильтром и notification.

**Тесты (по образцу `OrderNotificationHandlerTest.handle_setsMdcDuringSend_andClearsAfter`):**
- `InventoryReleasedHandlerTest` (order, 2): `doAnswer` на `txHelper.markCompensated(...)` — MDC в момент вызова + `MDC.get(...) == null` после handle; early-return (already processed) — MDC очищается в finally.
- `ReleaseCommandHandlerTest` (inventory, 1): `doAnswer` на `outbox.record(...)` — MDC в момент + cleanup.
- Mockito strict stubs: стабим только необходимое, без `lenient()`.

**Мутации:** T12-M1 (order `MDC.put` убран) — KILLED (1/1); T12-M2 (order `MDC.remove` убран) — KILLED (2/2); T12-M3 (inventory `MDC.put` убран) — KILLED (1/1); T12-M4 (inventory `MDC.remove` убран) — KILLED (1/1). Детали — mutation-report.

**Не сделано:** Loki + Alloy + Grafana datasource (M5c-3b).

**M5c-3a закрыт: 115/115 GREEN, 4 мутации KILLED.**

## M5c-3b — Loki + Alloy + Grafana datasource (23.12.2026)

**Контекст:** ТЗ 7.5 — «логи JSON в stdout → Loki → Grafana; единый поиск по correlationId, service, level»; критерий O2 (M5d) — «поиск по correlationId в Loki возвращает все логи саги end-to-end». До M5c-3b: ECS JSON-логи есть (M5a-1), correlationId в MDC всех 4 сервисов (M5a-1/2/3 + M5c-3a) — но Loki не было, визуального поиска логов нет.

**Решение (🟢 канон ТЗ 7.5):**
- **Loki `grafana/loki:3.7.11`** (фикс. версия, 2026-11-27) в docker-compose: порт 3100, `./loki/loki-config.yml:ro`, volume `loki-data:/loki`, `command: -config.file`. Config — single-node, filesystem storage, `schema v13` (tsdb), `allow_structured_metadata: true` (Loki 3.x — для structured metadata correlationId), `replication_factor: 1`, `inmemory` ring.
- **Alloy `grafana/alloy:v1.23.0`** (официальная замена Promtail — Promtail EOL 02.03.2026, факт): `discovery.docker` (через `/var/run/docker.sock:ro`) → `discovery.relabel` (regex `/(order-saga-.*)` → метка `container`) → `loki.source.docker` → `loki.process` (`stage.json` → `stage.labels` service+level, `stage.structured_metadata` correlationId) → `loki.write` (`http://loki:3100/loki/api/v1/push`). Volume `alloy-data:/var/lib/alloy/data` — позиции чтения (не перечитывать логи при рестарте).
- **Grafana datasource Loki** (provisioning `grafana/provisioning/datasources/loki.yml`): `type: loki`, `url: http://loki:3100`, `isDefault: false` (Prometheus остаётся default — дашборд метрик не сломан), `maxLines: 1000`.
- **Стратегия меток** (низкая кардинальность — канон): `service` (4 значения) + `level` (5 значений) — labels; `correlationId` (UUID, миллионы) — **structured metadata** (Loki 3.x). `container` — от relabel (`order-saga-*`). `service_name` — авто-фича Loki 3.x (бонус, не мешает).
- **O2** — поиск по correlationId через Grafana **Explore** (Loki datasource) — отдельный шаг M5d (полный сценарий POST /orders → saga → логи всех 4 сервисов).

**Runtime verify (факт 23.12.2026):**
- `docker ps` — 12 контейнеров Up (loki, alloy, grafana + 4 сервиса + 3 Postgres + Kafka + Prometheus)
- `curl localhost:3100/ready` → **HTTP 200 `ready`** (после ~15s grace — норма старта Loki)
- `curl localhost:3100/loki/api/v1/labels` → `["container","level","service","service_name"]` — `service` + `level` от Alloy
- `curl localhost:3100/loki/api/v1/query_range?query={service="order-service"}` → **STREAMS=1**, 50 строк (startup logs), labels `{container, level=INFO, service=order-service, service_name, detected_level}`
- `curl localhost:3000/api/datasources` → `Loki : loki : http://loki:3100 : default=False`, `Prometheus : prometheus : http://prometheus:9090 : default=True`
- **Structured metadata correlationId** — не проверена в startup-логах (в них нет correlationId — HTTP-фильтр не срабатывал); будет проверена в M5d (реальный POST /orders → notification logs → correlationId в structured metadata)

**Не сделано:** O2 (полный сценарий), O1–O5 (M5d), E2E + нагрузка (M6).

**M5c-3b закрыт: Loki + Alloy + Grafana datasource работают, 12 контейнеров, M5 — 8/8.**

## M5d — E2E критерии O1–O5 + GAP-fixes (24.12.2026)

**Контекст:** ТЗ 10.5 — критерии наблюдаемости O1–O5 («Демо»): O1 Grafana-дашборд, O2 Correlation ID end-to-end, O3 saga_compensations_total, O4 outbox_unpublished_count, O5 kafka_consumer_lag. До M5d: M5c закрыт (Prometheus + Grafana + Loki + Alloy, 4/4 targets), но E2E-демо не проводилось, критерии O1–O5 не подтверждены фактом.

**GAP-fixes, найденные и закрытые в M5d:**
- **GAP compose URL** (`53b1622`): `order-service` в docker-compose не имел `PRODUCT_SERVICE_URL`/`INVENTORY_SERVICE_URL` → fallback `localhost` в контейнере → 503 `product_unavailable` на первом сценарии. Fix: env добавлены (`product-service:8081`, `inventory-service:8083`). Урок: `application.properties` fallback `localhost` не работает в контейнере — compose должен задавать все URL явно.
- **GAP ТЗ 7.5 / O5** (`records_lag_max` = NaN): rolling-window метрики Kafka client (`_lag_max`, `_lag_avg`) — NaN при idle consumer (нет non-empty fetch → нет сэмплов). Прямой gauge `kafka_consumer_fetch_manager_records_lag` работает всегда (0 при caught up). Правка ТЗ: 7.5 → `records_lag` (основная), `_max` — peak (NaN при idle — норма); O5 → `records_lag`.
- **Grafana panel 5**: 2 target — `records_lag` (current, always) + `records_lag_max` (peak, when active). Title «Kafka consumer lag» (без «(max)»).
- **GAP 3A (логи happy path)**: `ProductService.getById` (Product fetched), `ReserveBatchService.reserveBatch` (ReserveBatch requested / reserved), `OrderService.createOrder` (Order created / Order confirmed). Логи — наблюдаемость, не контракт: **мутации не применимы** (log.info не меняет поведение; unit-тест на лог не пишем — доказательство = E2E Loki verify 4/4). Осознанное отступление от «мутация — доказательство» для не-контрактного кода.
- **Rebuild образов**: после code-изменений (M5c-3a, 3A) docker-образы order/inventory/product не пересобирались → в логах не было correlationId / новых логов. Fix: `docker compose build <svc>` + `up -d`. Урок: `up -d` без `--build` не пересобирает — берёт старый образ.

**Runtime verify — O1–O5 факт (24.12.2026):**
- **O1**: Grafana dashboard `order-saga-overview` — 6 панелей с данными: saga_state_count (7 статусов), outbox_unpublished_count (2), saga_compensations_total (1), notifications_sent_total (1), kafka_consumer lag (4), resilience4j_circuitbreaker_state (12)
- **O2 (компенсация B)**: corr `158eeb8a-38e4-4dd4-a7ff-a95dd1958c27` — **4/4 сервиса** в Loki: order, inventory, notification, product (structured metadata `correlationId`)
- **O2 (happy path)**: corr `724a0e05-4d20-43a6-936e-403fe0356baa` — **4/4 сервиса**, с правильными counts: order 2 (created+confirmed), inventory 2 (requested+reserved), product 1 (fetched), notification 1 (order.created) — GAP 3A закрыт полностью
- **O3**: `saga_compensations_total{reason="partial_reserve"} = 1` (компенсация B — partial_reserve, 409 → COMPENSATED)
- **O4**: `outbox_unpublished_count = 0` (order + inventory) — gauge работает, 0 в покое
- **O5**: `kafka_consumer_fetch_manager_records_lag = 0` (4 топика: order_created, order_cancelled, inventory_release_command, inventory_released); `_max` = NaN (норма для idle)
- Компенсация B: POST /orders qty 10 (> stock 5) → 409 → saga → COMPENSATING → release.command → inventory released → COMPENSATED; `saga_state_count{COMPENSATED} = 2` (два сценария)
- Happy path: POST /orders qty 5 (< stock 10) → 201 CONFIRMED; `saga_state_count{COMPLETED}` растёт

**M5 — 8/8 закрыт полностью** (M5a-1, M5a-2, M5a-3, M5b-1, M5b-2, M5c-1, M5c-2, M5c-3a/b + M5d = критерий вехи M5).

**Не сделано:** M6 (E2E + нагрузка), M7 (MVP closed, тег `v0.1.0-mvp`).

**M5d закрыт: O1–O5 подтверждены фактом, M5 — 8/8.**