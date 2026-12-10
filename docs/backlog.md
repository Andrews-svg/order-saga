# Backlog — order-saga

**Проект:** order-saga — OMS Transactional Core
**Создан:** 27.11.2026
**Статус:** живой документ

## Правила

- Каждая запись — конкретная, проверяемая задача с фактом закрытия.
- Приоритет: `P0` (до M3) / `P1` (до M7) / `P2` (post-MVP).
- При закрытии — запись в decisions-log/mutation-report, задача переезжает в «Закрыто».

## P0 — до M3 (архитектурные GAP)

| # | GAP | Источник | Факт закрытия |
|---|---|---|---|


## P1 — до M7

| # | GAP | Источник |
|---|---|---|

## P2 — post-MVP

| # | GAP | Источник |
|---|---|---|

## Закрыто

| # | GAP | Дата | Факт |
|---|---|---|---|
| errors-log 25.11 | 4 урока 25.11 + мета-урок ПАМЯТКА vs репо | 26.11.2026 | коммит `3415b25` |
| M-A5.1 | Мутация `send` → 3 RED → откат → GREEN | 26.11.2026 | коммит `3415b25` |
| CI #48 | Kafka Testcontainers `withImagePullPolicy(false)` в CI → Docker 404 | 27.11.2026 | коммит `9a318f2`, CI #52 зелёный |
| M-A5.2a | Тест `marksFailed_whenSendFutureFails` (async failedFuture) — ловит отсутствие `.get()` | 28.11.2026 | RED подтверждён, GREEN после отката |
| M-A5.2 | Мутация `.get()` → KILLED (retest) | 28.11.2026 | mutation-report 28.11 |
| M-A5.3 | Мутация FAILED-ветки → KILLED (2 RED) | 28.11.2026 | mutation-report 28.11 |
| GAP-400 | `HttpMessageNotReadableException` → 400 + тест | 28.11.2026 | M-GAP-400 KILLED |
| A1-refactor | `stock`/`total_quantity` → `inventory`/`available_qty`/`reserved_qty` + атомарный UPDATE | 30.11.2026 | 36 тестов GREEN, CI |
| A3.4 | Race idempotency: `Persistable` + `REQUIRES_NEW` (Awaitility не понадобился) | 01.12.2026 | 36 GREEN, M-A3.4 KILLED |
| A4.4 | Атомарность relay: per-event `OutboxEventTxHelper` (`@Transactional` на markSent/markFailed), батч без транзакции, Kafka вне транзакции | 01.12.2026 | 38 GREEN, M-A4.4 KILLED |
| M3.1 | order-service: V1 по ТЗ 5.3 + домен `Order`/`OrderItem`/`SagaState`/`OutboxEvent` + 3 repository + `@EntityGraph` на `findById` | 02.12.2026 | 3/3 GREEN, M3.1 CHECK-мутация KILLED |
| M3.2 | order-service: POST /orders — одна транзакция `Order(CREATED)` + `SagaState(STARTED, CREATE_ORDER)`; DTO с validation; `totalAmount` из items | 03.12.2026 | 7/7 GREEN, M3.2 @Transactional-мутация KILLED |
| M3.3 | order-service: sync шаг «проверка каталога» — `ProductClient` (RestClient) `GET /products/{id}`, `saga: PRODUCT_CHECKED` или `FAILED + orders: CANCELLED` + 422 | 03.12.2026 | 8/8 GREEN, M3.3 markFailed-мутация KILLED |
| M3.4.1 | inventory: V4 `reserves` (ТЗ 5.4) + `Reserve` entity + `ReserveRepository` (findByOrderId), CHECK status ACTIVE/RELEASED | 05.12.2026 | 2/2 GREEN, CHECK-мутация KILLED |
| M3.4.2 | inventory: plural `POST /inventory/reserves` (`orderId` + `items[]` → `reserveIds[]`), partial reserve 409 с `reservedItems[]` (ТЗ 398), `ReserveTxHelper` per-item TX, `PartialReserveException` → 409 | 05.12.2026 | 3/3 GREEN, M3.4.2 reserve-save-мутация KILLED |
| M3.4.3 | order: `InventoryClient` (RestClient → `POST /inventory/reserves`), `markReserved`/`markCompensating` + payload `reserveIds[]`, 409 → `inventory_unavailable` | 05.12.2026 | 9/9 GREEN, M3.4.3 markCompensating-мутация KILLED |
| M3.4.4 | order: `InventoryClient` парсит 409-тело (`reservedItems[].reserveId`), `PartialReserveException.reserveIds` реальный | 05.12.2026 | 10/10 GREEN, M3.4.4 parse-мутация KILLED |
| GAP-order-partial-reserve-ids | order: `InventoryClient` парсит 409-тело (`reservedItems[].reserveId`) → реальный `reserveIds` для компенсации частичного резерва | 05.12.2026 | M3.4.4, M3.4.4 parse-мутация KILLED |
| README fence | ~~Незакрытый fence в разделе Architecture~~ **НЕАКТУАЛЕН 06.12.2026** — fence count = 0, README переписан ранее, блоков кода нет | README |
| 404 ErrorResponse body | `getById_notFound_returns404`: тип `ErrorResponse` + 5 ассертов (status, error, path, timestamp, message) | 06.12.2026 | mutation 404-body KILLED (10/10 GREEN) |
| Outbox PENDING assert | `OutboxIntegrationTest`: `PENDING или SENT` + инвариант `sentAt != null ⇔ SENT` (tolerant к включённому relay, детерминизм на текущих настройках сохранён) | 06.12.2026 | test-hygiene, 43/43 GREEN, без мутации (не coverage) |
| @ConditionalOnProperty (B) | `OutboxRelay` разделён: логика без `@Scheduled` (тесты инжектят вручную), расписание в `OutboxRelayScheduler` с `@ConditionalOnProperty(name="outbox.relay.enabled", matchIfMissing=true)`. Тесты: `enabled=false` (вместо initial-delay=3600000) | 06.12.2026 | 43/43 GREEN; test-hygiene, без мутации (не coverage) |
| deprecated API | `AbstractKafkaIntegrationTest`: `KafkaContainer` -> `ConfluentKafkaContainer` (Testcontainers 1.21, `org.testcontainers.kafka`); `withImagePullPolicy` не deprecated — оставлен | 06.12.2026 | 43/43 GREEN, deprecated warning исчез |
| Kafka dual listener | Kafka: `PLAINTEXT://localhost:9092` (хост) + `INTERNAL://kafka:29092` (Docker); inventory env `SPRING_KAFKA_BOOTSTRAP_SERVERS=kafka:29092`, `depends_on: kafka` | 06.12.2026 | TCP OK to kafka:29092 из контейнера, стек healthy |
| GAP-inv-reserves | inventory: V4 `reserves` (M3.4.1) + plural `POST /inventory/reserves` с `orderId`/`reserveIds[]`/`reservedItems[]` (M3.4.2) | 05.12.2026 | M3.4.1 + M3.4.2, CI #72/#73 |
| inventory 18.11 (переформулирован) | Формулировка «падение inventory-service 18.11» ошибочна: 18.11 — день M1 (product-service), inventory ещё не существовал (M2 с 20.11). Факт: временный CI-фейл прогона M1, закрыт коммитами того же дня; код-баг не подтверждён | 06.12.2026 | git log 17–19.11: 14 коммитов product-service, CI #52+ зелёные |
| Spring context count | Принято как есть: 4 HikariPool — следствие разных cache keys (mock/spy/Kafka), не баг. Изоляция тестов > скорость прогона. Разбор cache key — post-MVP | 06.12.2026 | decisions-log 06.12 |
| outbox-model | inventory: модель `outbox` приведена к ТЗ 5.4 (UUID id, payload JSONB + @JdbcTypeCode, published_at NULL=PENDING, partial-индекс WHERE published_at IS NULL). FAILED/sent_at/status удалены. V5 DROP+CREATE. A4.4 superseded, rollback-тест удалён | 06.12.2026 | M3.4.5, 43/43 GREEN, 3 мутации KILLED |
| GAP-order-relay | order: outbox-relay инфраструктура (M3.5a) + использование (M3.5b) — `confirmOrder` → `CONFIRMED` + `order.created` атомарно в TX3. Happy path end-to-end (ТЗ 6.2 шаг 4) | 07.12.2026 | M3.5a+M3.5b, 21/21 GREEN, 6 мутаций KILLED (3+3) |
| GAP-envelope-format | order + inventory: конверт ТЗ 5.8 (messageId, correlationId, sagaId, orderId, eventType, version, timestamp, payload). `sagaId` — только order-события; `orderId` nullable для per-item (решение A). Два вида inventory-событий (решение C): батч `inventory.reserved` (aggregate = orderId, для саги) vs per-item `inventory.stock.*` (aggregate = productId, observability). `X-Correlation-Id` сквозной на всех write-эндпоинтах. Компенсация батча (C). | 09.12.2026 | M3.5c-1+M3.5c-2, order 22/22 + inventory 45/45 GREEN, 7 мутаций KILLED (3+4) |
| GAP-inv-consumer | inventory: consumer `inventory.release.command` → отмена резервов → outbox `inventory.released`; order consumer `inventory.released` → saga `COMPENSATED`, order `CANCELLED`, outbox `order.cancelled`. Идемпотентность — `processed_messages` (inventory V6 + entity обоих). @EnableKafka + consumer-properties. ТЗ 6.4 шаги 4–6 (компенсация B) | 10.12.2026 | M3.6, 71/71 GREEN (24+47), 5 мутаций KILLED |
