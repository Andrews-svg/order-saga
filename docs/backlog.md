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
| A3.4 | **RED подтверждён 01.12:** race → double reserve (`reservedQty=60`, оба 2xx). Причина: `save()` на non-null `@Id` делает `merge()` (UPDATE, не INSERT) → PK conflict не возникает. Фикс: `IdempotencyKey implements Persistable<String>` (`isNew()` по `createdAt==null`) + `catch DataIntegrityViolationException` + `@Transactional(REQUIRES_NEW)` re-read + `Awaitility`. Тест `reserve_sameKeyConcurrent_*` — `@Disabled`, включить после фикса | mutation-report M-A3.3 SURVIVED + факт 01.12 | тест GREEN после снятия `@Disabled`, мутация |
| A4.4 | Атомарность relay: два PENDING, второе падает на `save` → первое тоже откатывается (PENDING) | mutation-report A4-M3 SURVIVED | тест RED до фикса, GREEN после |


## P1 — до M7

| # | GAP | Источник |
|---|---|---|
| @TestPropertySource | 3 Spring context (HikariPool-1/2/3, факт 26.11). Убрать `@TestPropertySource` в `OutboxRelayKafkaIntegrationTest` | errors-log 22.11 |
| Outbox PENDING assert | `reserve_createsPendingOutboxEvent` ассертит `PENDING` — race-уязвим. → «PENDING или SENT» | mutation-report A5 |
| README fence | Незакрытый fence в разделе Architecture | README |
| 404 ErrorResponse body | `getById_notFound_returns404` проверяет статус, не тело | mutation-report M1 |
| @ConditionalOnProperty (B) | Заменить test-profile на `@ConditionalOnProperty(name="outbox.relay.enabled")` | decisions-log 25.11 |

## P2 — post-MVP

| # | GAP | Источник |
|---|---|---|
| inventory 18.11 | Падение `inventory-service` 18.11 — причина не установлена | ПАМЯТКА v6 |
| Kafka dual listener | `localhost:9092` + `kafka:9092` для Docker-хоста | ПАМЯТКА v6 |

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
| A1-refactor | stock/	otal_quantity → inventory/vailable_qty/eserved_qty + атомарный UPDATE | 30.11.2026 | 36 тестов GREEN, CI |

