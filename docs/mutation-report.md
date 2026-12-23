# Мутационный отчёт — order-saga

**Проект:** order-saga — OMS Transactional Core
**Создан:** 17.11.2026
**Метод:** ручной мутационный тест (без PIT)
**Принцип:** тест зелёный ≠ тест ловит баг. Мутация — единственное доказательство.

## M1 — product-service

Правила: каждая мутация — цикл «сломать → прогон → RED → откат → GREEN → запись». **KILLED** — ≥1 тест упал (RED). **SURVIVED** — все тесты зелёные при сломанном коде = дыра в покрытии, разбор отдельно.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M1 | `create`: `return toResponse(saved)` → `return null` | `ProductService.java:30` | `ProductServiceTest.create_shouldSaveAndReturnResponse` (NPE) + `ProductControllerIntegrationTest`: `createProduct_returns201WithBody`, `getById_returns200`, `getAll_returnsList`, `update_returns200WithUpdatedBody`, `delete_returns204` (5 через helper `createProduct`, assert на строке 40) | KILLED (6/17) |
| M2 | `getById` + `update`: `.orElseThrow(() -> new ProductNotFoundException(id))` → `.orElse(null)` | `ProductService.java:36,50` | `ProductServiceTest.getById_shouldThrow_whenNotFound`, `update_shouldThrow_whenNotFound` (AssertionError: NPE вместо исключения) + `ProductControllerIntegrationTest.getById_notFound_returns404`, `update_notFound_returns404` (AssertionFailedError: 500 вместо 404, NPE перехвачен `handleGeneric`) | KILLED (4/17) |
| M3 | `getAll`: `return repository.findAll().stream()` → `...stream().limit(0)` | `ProductService.java:42` | **Retest после M3a:** Unit `ProductServiceTest.getAll_shouldReturnAll` (AssertionError, строка 93) + Integration `ProductControllerIntegrationTest.getAll_returnsList` (AssertionError, строка 87). Первый прогон: unit SURVIVED — теста не было | KILLED (2/18) |
| M3a | **Находка:** unit-покрытие `getAll` отсутствовало | `ProductServiceTest.java` | Unit-теста `getAll` не было — 7 тестов покрывали `create`, `getById`×2, `update`×2, `delete`×2, но не `getAll`. **Закрыто:** добавлен `getAll_shouldReturnAll` (Mockito, `verify(repository).findAll()`), прогон 18/18 green, M3-retest = KILLED (2/18) | CLOSED |
| M4 | `update`: `product.setName(request.name())` закомментирован (точечно через `Substring`, не затронут `create`) | `ProductService.java:51` | `ProductServiceTest.update_shouldUpdateFieldsAndReturnResponse_whenFound` (AssertionFailedError, строка 113: name="Old", ждали "New") + `ProductControllerIntegrationTest.update_returns200WithUpdatedBody` (AssertionFailedError, строка 103: name="Laptop", ждали "Laptop Pro") | KILLED (2/18) |
| M5 | `delete`: `repository.deleteById(id)` закомментирован (ветка `existsById`/not-found цела) | `ProductService.java:63` | `ProductServiceTest.delete_shouldDelete_whenExists` (WantedButNotInvoked, строка 136: `verify(repository).deleteById` не сработал) + `ProductControllerIntegrationTest.delete_returns204` (AssertionError, строка 128: `findById` не пуст — запись осталась). `delete_notFound_returns404` зелёный — точечность | KILLED (2/18) |
| M6 | `toResponse`: `name` ↔ `description` перепутаны (плейсхолдер `__TMP__` после провала двойного `-replace`) | `ProductService.java:69,70` | **Retest после M6a:** Unit 4 RED (create:53, getById:70, getAll:95, update:113) + Integration 4 RED (createProduct:48, getById:65, update:105, **getAll:89**). Первый прогон: `getAll_returnsList` SURVIVED — GAP M6a | KILLED (8/18) |
| M6a | **Находка:** integration `getAll_returnsList` не проверял name/description — только size + id | `ProductControllerIntegrationTest.java:89-90` | Мутация `toResponse` перепутала поля, integration `getAll_returnsList` не упал (первый прогон). **Закрыто:** добавлены assert на `name` (строка 89) и `description` (строка 90). Retest M6: `getAll_returnsList` падает на строке 89 → KILLED (8/18) | CLOSED |
| M7 | `handleNotFound`: `ResponseEntity.status(NOT_FOUND)` → `INTERNAL_SERVER_ERROR` (тело `ErrorResponse` не тронуто) | `GlobalExceptionHandler.java:26` | **Integration 3 RED:** `getById_notFound_returns404`:74, `update_notFound_returns404`:118, `delete_notFound_returns404`:139 (статус 500 вместо 404). **Unit 3 зелёных** — проверяют `ProductNotFoundException` из сервиса, не HTTP-статус | KILLED (3/18) |
| M8 | `handleValidation`: `ResponseEntity.status(BAD_REQUEST)` → `INTERNAL_SERVER_ERROR` (тело `ErrorResponse` не тронуто) | `GlobalExceptionHandler.java:42` | **Integration 2 RED:** `create_blankName_returns400`:149, `create_nullPrice_returns400`:159 (500 вместо 400). **Unit зелёные** — `ProductServiceTest` не проходит через `@Valid`/Spring MVC | KILLED (2/18) |
| M9 | `ProductController.create`: `ResponseEntity.status(CREATED)` → `OK` (201 → 200) | `ProductController.java:34` | **Integration 5 RED, все на строке 39 (helper `createProduct`, assert CREATED):** `createProduct_returns201WithBody`, `getById_returns200`, `getAll_returnsList`, `update_returns200WithUpdatedBody`, `delete_returns204`. **Зелёные 13:** `create_blankName/NullPrice` (прямой POST), 3 not-found, 7 unit | KILLED (5/18) |
| M10 | `ProductRequest.price`: `@NotNull` закомментирован | `ProductRequest.java:18` | `ProductControllerIntegrationTest.create_nullPrice_returns400`:159 (AssertionFailedError — без `@NotNull` валидация пропустила null, статус не 400). `create_blankName_returns400` зелёный (`@NotBlank` цел), unit'ы зелёные (вне Bean Validation) | KILLED (1/18) |

## Итог M1 — mutation score

| Метрика | Значение |
|---|---|
| Мутаций проведено | 10 |
| KILLED | 10/10 (100%) |
| GAP найдено | 2 (M3a — unit `getAll`, M6a — integration `getAll` поля) |
| GAP закрыто фактом (retest) | 2/2 |
| Тестов до серии | 17 |
| Тестов после серии | 18 (+unit `getAll`) |
| Уроков | unit ≠ integration (слои), helper = общая точка, точечность через `Substring`, плейсхолдер при пересечении replace |

**Вывод:** тесты ловят баги. Не «зелёные», а «ловят» — доказано 10 мутациями и 2 retest'ами.
| M-A3.1 | `IdempotencyService.hash()`: возврат константы `"constant"` вместо SHA-256 | `IdempotencyService.java:67` | `IdempotencyIntegrationTest.reserve_sameKeyDifferentPayload_returns409`:89 (AssertionFailedError: expected 409, got 200 — hash «совпал», вернулся кэш). Зелёные 21: `sameKeySamePayload` (кэш не про hash), `withoutKey` (hash не вызывается) | KILLED (1/22) |
| M-A3.2 | `IdempotencyService.execute`: `if (existing.isPresent())` → `if (false && ...)` — кэш никогда не используется | `IdempotencyService.java:33` | **3 RED:** `reserve_sameKeySamePayload`:71 (reserved=60 вместо 30), `release_sameKeySamePayload`:122 (второй release → 409 вместо 200), `reserve_sameKeyDifferentPayload`:89 (без кэша второй action → save падает на PK → 500 вместо 409). `withoutKey` зелёный | KILLED (3/22) |
| M-A3.3 | `IdempotencyService.execute`: `@Transactional` убран | `IdempotencyService.java:28` | **22/22 green** — последовательный сценарий (action + save успешны) не требует атомарности. Spring создаёт две неявные транзакции, обе коммитятся | **SURVIVED** |
| M-A3.3a | **Находка:** тесты не проверяют атомарность (rollback при падении `save`) | `IdempotencyIntegrationTest` | Атомарность нужна только в **race** (два параллельных запроса с одним ключом). Последовательные тесты не ловят. **Backlog A3.4:** race-тест (`@Transactional(REQUIRES_NEW)` для re-read), 2 потока + `CountDownLatch` + `Awaitility` | GAP |
| M-A3.4 | `IdempotencyService.resolve`: `!equals(hash)` → `equals(hash)` — логика перевёрнута | `IdempotencyService.java:43` | **3 RED:** `reserve_sameKeySamePayload`:70 (hash совпал → 409 вместо 200), `release_sameKeySamePayload`:122 (409 вместо 200), `reserve_sameKeyDifferentPayload`:89 (hash не совпал → кэш → 200 вместо 409). `withoutKey` зелёный | KILLED (3/22) |

## Итог A3 — идемпотентность

| Метрика | Значение |
|---|---|
| Мутаций | 4 |
| KILLED | 3 (M-A3.1 hash, M-A3.2 кэш, M-A3.4 сравнение) |
| SURVIVED | 1 (M-A3.3 @Transactional) |
| GAP | 1 (M-A3.3a: атомарность/race → backlog A3.4) |
| Тестов A3 | 6 новых (2 repository + 4 integration idempotency) |
| Всего тестов | 22 |

**Итог:** последовательная идемпотентность покрыта фактом. Атомарность (race) — GAP, записан честно.
| A4-M1 | `StockService.reserve`: `outbox.record(EVENT_RESERVED, ...)` закомментирован | `StockService.java:55` | `StockServiceTest.reserve_shouldIncreaseReserved_whenAvailableEnough`:55 (WantedButNotInvoked — verify(outbox).record не сработал) + `OutboxIntegrationTest.reserve_createsPendingOutboxEvent`:63 (AssertionError: hasSize(1) → 0). `release_createsPendingOutboxEvent` зелёный — точечность | KILLED (2/30) |
| A4-M2 | `OutboxRelay.publishPending`: `setStatus(SENT)` и `setSentAt(now)` закомментированы (log и save остались) | `OutboxRelay.java:34,35` | `OutboxRelayIntegrationTest.publishPending_marksPendingAsSent`:46 (AssertionError: allMatch SENT → PENDING) + `publishPending_skipsAlreadySent`:61 (AssertionError: findByStatus PENDING не пуст). `publishPending_noop_whenNoPending` зелёный | KILLED (2/30) |
| A4-M3 | `OutboxRelay.publishPending`: `@Transactional` убран | `OutboxRelay.java:28` | **SURVIVED (0 RED)** — 30/30 зелёные. Тесты проверяют успех (PENDING → SENT), не откат при падении события. Без теста «одно событие падает → все откатились» отсутствие `@Transactional` невидимо | SURVIVED → GAP A4.4 |
| A4.4 | ~~GAP: атомарность relay не покрыта~~ **ЗАКРЫТ 01.12.2026** — per-event `@Transactional` через `OutboxEventTxHelper` (markSent/markFailed), батч без транзакции, Kafka send вне транзакции. Тест `OutboxRelayRollbackIntegrationTest` | `OutboxEventTxHelper.java`, `OutboxRelay.java` | RED до фикса (исключение из markFailed обрывало батч), GREEN после, 38 GREEN | **ЗАКРЫТ** |
| M-A4.4 | `OutboxRelay.publishOne`: внутренний `try/catch` вокруг `txHelper.markFailed(...)` убран — исключение вырывается из батча | `OutboxRelay.java:56` | `OutboxRelayRollbackIntegrationTest.publishPending_failureOnOneEventSave_doesNotAbortRemaining`:67 (RuntimeException из publishPending) | **KILLED** |

## A5 — outbox relay → Kafka

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M-A5.1 | `OutboxRelay.publishOne`: `kafkaTemplate.send(...).get(...)` убран (заменён комментарием `// M-A5.1: send disabled`) | `OutboxRelay.java:42` | **Unit 2 RED:** `publishPending_sendsToKafkaAndMarksSent`:56 (WantedButNotInvoked — send не вызван), `publishPending_marksFailedAndContinues_whenSendThrows`:75 (AssertionFailedError — failing стал SENT, не FAILED). **Integration 1 RED:** `OutboxRelayKafkaIntegrationTest.publishPending_sendsRealMessageToKafka_andMarksSent`:69 (IllegalStateException — сообщение не ушло). **Зелёные:** `noop_whenNoPending` (send и так не ждали) | KILLED (3/3) |

**Итог A5 (на 26.11):** 1 мутация — KILLED. M-A5.2/M-A5.3 — ⬜.

| M-A5.2 | `OutboxRelay.publishOne`: `.get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)` убран | `OutboxRelay.java:43` | **0 RED — SURVIVED.** `publishPending_sendsToKafkaAndMarksSent` — mock возвращает completedFuture(null), статус SENT и без `.get()`. `publishPending_marksFailedAndContinues_whenSendThrows` — синхронный `thenThrow`, ловится `catch(Exception)` без `.get()`. **GAP:** нет теста на async-failedFuture (Kafka падает внутри CompletableFuture → без `.get()` исключение не вылетает → событие останется SENT вместо FAILED) | SURVIVED → GAP M-A5.2a |

**Retest M-A5.2 (после M-A5.2a):** тест `publishPending_marksFailed_whenSendFutureFails` добавлен (async failedFuture → событие должно быть FAILED). Мутация `.get(...)` убрана → **RED** на строке 90 (AssertionFailedError: SENT вместо FAILED), 3 остальных GREEN → точечность. Откат → GREEN 4/4. **M-A5.2 = KILLED (retest).**

| M-A5.3 | `OutboxRelay.publishOne`: `event.setStatus(STATUS_FAILED);` убран (заменён комментарием `/* M-A5.3 */`) | `OutboxRelay.java:50` | **Unit 2 RED:** `marksFailedAndContinues_whenSendThrows`:75 (AssertionFailedError — PENDING вместо FAILED), `marksFailed_whenSendFutureFails`:90 (то же). **GREEN:** `sendsToKafkaAndMarksSent`, `noop_whenNoPending` — точечность | KILLED (2/4) |

**Итог A5 (на 28.11):** 3 мутации — M-A5.1 KILLED (3 RED), M-A5.2 SURVIVED → тест M-A5.2a → KILLED (retest, 1 RED), M-A5.3 KILLED (2 RED). Все три доказаны фактом.
## GAP-400 — malformed JSON

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M-GAP-400 | `handleMalformedJson` убран (`@ExceptionHandler(HttpMessageNotReadableException.class)`) | `GlobalExceptionHandler.java:69` | `StockControllerIntegrationTest.reserve_malformedJson_returns400`:129 (500 вместо 400). 7 остальных GREEN | KILLED (1/8) |

## A3.4 — race idempotency (retest)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M-A3.4 | `IdempotencyKey`: убран `implements Persistable<String>` + сняты `@Override` с `getId()`/`isNew()` | `IdempotencyKey.java:14` | `IdempotencyIntegrationTest.reserve_sameKeyConcurrent_returnsSameResponseAndReservesOnce`:165 (AssertionFailedError — двойной резерв вернулся: `reservedQty=60`). Остальные 4 GREEN | **KILLED** (1/5) |

**Итог A3.4:** race-тест написан (`CountDownLatch` + 2 потока) → RED подтвердил GAP (`reservedQty=60`, оба 2xx). Фикс: `Persistable<String>` (`isNew()` по `createdAt`) → `persist()` вместо `merge()` + `catch DataIntegrityViolationException` + `readExisting` в новой транзакции через `IdempotencyTxHelper`. GREEN после фикса. Мутация → KILLED.

## M3.1 — order-service: V1 + домен + repository (02.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.1 | `V1__init.sql`: `CHECK (status IN ('CREATED','CONFIRMED','CANCELLED'))` на `orders.status` убран | `V1__init.sql:7` | `OrderRepositoryIntegrationTest.save_rejectsInvalidStatus_byCheckConstraint`:67 (AssertionError — `NOT_A_STATUS` сохранился без исключения). Остальные 2 GREEN — точечность | **KILLED** |

**Итог M3.1:** GREEN 3/3 → мутация CHECK → RED 1/3 (точечно) → откат → GREEN 3/3.

## M3.2 — POST /orders: атомарность Order + SagaState (03.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.2 (1-й прогон) | `OrderService.createOrder`: `@Transactional` убран | `OrderService.java:31` | **SURVIVED** — 6/6 GREEN. Тесты проверяли happy-path и 400-валидацию, сценария «saga save падает» не было. GAP в тестах, не в коде | SURVIVED → GAP |
| M3.2-GAP | Тест `OrderServiceTransactionalityIntegrationTest.createOrder_whenSagaSaveFails_rollsBackOrder` добавлен (`@MockitoSpyBean SagaStateRepository.save` → throw; assert `orderRepository.count() == 0`) | — | GREEN с `@Transactional` | GAP закрыт |
| M3.2 (retest) | `@Transactional` убран повторно | `OrderService.java:31` | `OrderServiceTransactionalityIntegrationTest`:65 (AssertionFailedError — `count() != 0`, order не откатился) | **KILLED** |

**Итог M3.2:** 1-й прогон SURVIVED → вскрыт GAP в тестах → тест атомарности добавлен → retest KILLED. Урок: мутация без теста = GAP, не «плохая мутация».

## M3.3 — sync-шаг «проверка каталога»: компенсация A (03.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.3 | `OrderService.createOrder`: `txHelper.markFailed(...)` в catch убран (компенсация A отключена) | `OrderService.java:27` | `OrderCatalogCheckCompensationIntegrationTest.createOrder_whenProductNotFound_returns422_cancelsOrder_failsSaga`:79 (AssertionFailedError — order остался CREATED, не CANCELLED) | **KILLED** (1/1) |

**Итог M3.3:** GREEN 8/8 → мутация markFailed → RED 1/1 (точечно) → откат → GREEN 8/8. KILLED с первого прогона: тест-дизайн верный, GAP не вскрылся.

## M3.4.1 — inventory: `reserves` table (05.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.4.1 | `V4__reserves.sql`: `CHECK (status IN ('ACTIVE','RELEASED'))` убран | `V4__reserves.sql:7` | `ReserveRepositoryIntegrationTest.save_rejectsInvalidStatus_byCheckConstraint`:54 (AssertionError — `NOT_A_STATUS` сохранился). 1 GREEN — точечность | **KILLED** (1/2) |

**Итог M3.4.1:** GREEN 2/2 → мутация CHECK → RED 1/2 → откат → GREEN 2/2.

## M3.4.2 — inventory: plural `POST /inventory/reserves` (05.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.4.2 | `ReserveTxHelper.reserveOne`: `return reserveRepository.save(reserve)` → `return reserve` (без save) | `ReserveTxHelper.java:32` | **2 RED из 3:** `ReserveBatchIntegrationTest.reserveBatch_allItemsAvailable_returns200AndPersistsActiveReserves`:74 (reserves hasSize(2) → 0), `reserveBatch_secondItemInsufficient_returns409WithPartialReserved`:103 (reserves hasSize(1) → 0). `emptyItems_returns400` GREEN — точечность | **KILLED** (2/3) |

**Итог M3.4.2:** GREEN 3/3 → мутация reserve-save → RED 2/3 → откат → GREEN 3/3.

## M3.4.3 — order: InventoryClient, RESERVED/COMPENSATING (05.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.4.3 | `OrderService.createOrder`: `txHelper.markCompensating(...)` в catch убран (компенсация B отключена) | `OrderService.java:47` | `OrderReserveCompensationIntegrationTest.createOrder_whenInventoryReturns409_returns409AndSagaCompensating`:71 (AssertionFailedError — saga осталась PRODUCT_CHECKED, не COMPENSATING) | **KILLED** (1/1) |

**Итог M3.4.3:** GREEN 9/9 → мутация markCompensating → RED 1/1 (точечно) → откат → GREEN 9/9. **Два бага тестовой инфраструктуры найдены по ходу (не в коде):** (1) мок `SagaStateRepository.save` из `OrderServiceTransactionalityIntegrationTest` не протекал — реальная причина была в HTTP/2; (2) `RestClient` по умолчанию шёл HTTP/2 → 409 обрывался `EOFException` → 500. Фикс: `spring.http.client.factory=simple`. Полезный урок: 500 в интеграционном тесте ≠ баг кода, читать стек сервера, а не теста.

## M3.4.4 — order: парсинг 409-тела `reservedItems[].reserveId` (05.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.4.4 | `InventoryClient.parseConflict`: `return new PartialReserveException(orderId, ids)` → `List.of()` (парсинг отключён) | `InventoryClient.java:58` | `OrderReserveCompensationIntegrationTest.createOrder_whenPartialReserve409_parsesReserveIdsIntoPayloadAndResponse`:94 (AssertionError — `reserveIds` пуст вместо 1). Второй тест зелёный — точечность | **KILLED** (1/2) |

**Итог M3.4.4:** GREEN 10/10 → мутация parse → RED 1/2 → откат → GREEN 10/10.

## 404-body — product-service: тело ErrorResponse (06.12.2026)

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| 404-body | `GlobalExceptionHandler.handleNotFound`: `request.getRequestURI()` → `"mutated-path"` | `GlobalExceptionHandler.java:24` | `ProductControllerIntegrationTest.getById_notFound_returns404`:81 (AssertionFailedError — `body.path()` ≠ `/products/{id}`). 9 остальных GREEN — точечность | **KILLED** (1/10) |

**Итог 404-body:** GREEN 10/10 → мутация path → RED 1/10 → откат → GREEN 10/10. Долг закрыт: тест проверяет тело (`ErrorResponse` + 5 ассертов), а не только статус.

## M3.4.5 — inventory: outbox-model A → канон ТЗ 5.4 (06.12.2026)

Закрытие долга `outbox-model` (P1). Модель inventory приведена к ТЗ 5.4: `UUID id`, `payload JSONB` + `@JdbcTypeCode`, `published_at` (NULL = PENDING), partial-индекс `WHERE published_at IS NULL`. FAILED/sent_at/status удалены.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.4.5-M1 | `OutboxRelay.publishPending`: `repository.findByPublishedAtIsNullOrderByCreatedAtAsc()` → `repository.findAll()` (публикуем уже опубликованные, дубли в Kafka) | `OutboxRelay.java:32` | **4 RED из 4 unit:** `OutboxRelayUnitTest.publishPending_skipsFailedAndContinues_whenSendThrows`:80 (WantedButNotInvoked), `sendsToKafkaAndMarksPublished`:60 (WantedButNotInvoked), `keepsUnpublished_whenSendFutureFails` (UnnecessaryStubbing), `noop_whenNoUnpublished` (UnnecessaryStubbing) | **KILLED** (4/4) |
| M3.4.5-M2 | `OutboxEventTxHelper.markPublished`: `event.setPublishedAt(OffsetDateTime.now())` убран (published_at остаётся NULL, событие публикуется повторно каждый тик) | `OutboxEventTxHelper.java:23` | **3 RED:** `OutboxRelayIntegrationTest.publishPending_marksUnpublishedAsPublished`:58, `publishPending_skipsAlreadyPublished`:71, `OutboxRelayKafkaIntegrationTest.publishPending_sendsRealMessageToKafka_andMarksPublished`:73 | **KILLED** (3/3) |
| M3.4.5-M3 | `OutboxRelay.publishOne`: `txHelper.markPublished(event.getId())` добавлен в outer catch (при ошибке send помечаем опубликованным — at-most-once, тихая потеря) | `OutboxRelay.java:49` | **2 RED:** `OutboxRelayUnitTest.publishPending_skipsFailedAndContinues_whenSendThrows`:79 (NeverWantedButInvoked), `publishPending_keepsUnpublished_whenSendFutureFails`:95 (NeverWantedButInvoked) | **KILLED** (2/2) |

**Итог M3.4.5:** GREEN 43/43 → M1 → RED 4 → откат → M2 → RED 3 → откат → M3 → RED 2 → откат → GREEN 43/43. Все три мутации KILLED. Долг `outbox-model` закрыт.

**Supersedes A4.4:** механика A4.4 (`markFailed` в собственном try/catch для атомарности батча) больше не нужна — единственный writer в БД `markPublished`, идемпотентный. `OutboxRelayRollbackIntegrationTest` удалён. Побочный эффект: удаление `@MockitoSpyBean OutboxEventRepository` + `@MockitoBean KafkaTemplate` из этого класса снижает Spring context count на 1 (долг `Spring context count` — переоценка в сторону «лучше»).

**Уроки (в errors-log):**
- JSONB при roundtrip нормализует payload (whitespace + порядок ключей) — сравнение строкой запрещено, только `JsonNode`.
- `ObjectMapper.readTree` бросает checked `JsonProcessingException` — метод обязан `throws Exception`.

## M3.5a — order: outbox-relay инфраструктура (07.12.2026)

Закрытие GAP-order-relay: order получил outbox-relay-инфраструктуру (копия проверенного паттерна inventory после A). Использование relay (`order.created` при `CONFIRMED`) — M3.5b.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.5a-M1 | `OutboxRelay.publishPending`: `repository.findByPublishedAtIsNullOrderByCreatedAtAsc()` → `repository.findAll()` | `OutboxRelay.java:32` | **4 RED из 4 unit:** `OutboxRelayUnitTest.publishPending_skipsFailedAndContinues_whenSendThrows`:80 (WantedButNotInvoked), `sendsToKafkaAndMarksPublished`:60 (WantedButNotInvoked), `keepsUnpublished_whenSendFutureFails` (UnnecessaryStubbing), `noop_whenNoUnpublished` (UnnecessaryStubbing) | **KILLED** (4/4) |
| M3.5a-M2 | `OutboxEventTxHelper.markPublished`: `event.setPublishedAt(OffsetDateTime.now())` убран | `OutboxEventTxHelper.java:23` | **3 RED:** `OutboxRelayIntegrationTest.publishPending_marksUnpublishedAsPublished`:58, `publishPending_skipsAlreadyPublished`:71, `OutboxRelayKafkaIntegrationTest.publishPending_sendsRealMessageToKafka_andMarksPublished`:73 | **KILLED** (3/3) |
| M3.5a-M3 | `OutboxRelay.publishOne`: `txHelper.markPublished(event.getId())` добавлен в outer catch (at-most-once, тихая потеря) | `OutboxRelay.java:49` | **2 RED:** `OutboxRelayUnitTest.publishPending_skipsFailedAndContinues_whenSendThrows`:79 (NeverWantedButInvoked), `publishPending_keepsUnpublished_whenSendFutureFails`:95 (NeverWantedButInvoked) | **KILLED** (2/2) |

**Итог M3.5a:** GREEN 21/21 → M1 → RED 4 → откат → M2 → RED 3 → откат → M3 → RED 2 → откат → GREEN 21/21. Все три мутации KILLED. GAP-order-relay закрыт (инфраструктурная часть).

**Тестов в order:** 10 → 21 (+11: 3 repo, 4 unit, 3 integration, 1 Kafka).

## M3.5b — order: `confirmOrder` + `CONFIRMED` + `order.created` (07.12.2026)

Закрытие ТЗ 6.2 шаг 4 — happy path end-to-end. `confirmOrder` — TX3 после `markReserved` (TX2): saga `COMPLETED`, order `CONFIRMED`, `outboxService.record("order.created", ...)` — атомарно. Разделение TX2/TX3 = сценарий recovery D (ТЗ 6.6, M3.7).

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.5b-M1 | `OrderTxHelper.confirmOrder`: `outboxService.record("order.created", ...)` убран (событие не публикуется) | `OrderTxHelper.java:111` | `OrderControllerIntegrationTest.createOrder_returns201_persistsOrderAndSagaState`:85 (`outbox hasSize(1)` → 0). Статусы CONFIRMED/COMPLETED зелёные — точечность | **KILLED** (1/1) |
| M3.5b-M2 | `OrderTxHelper.confirmOrder`: `order.setStatus(ORDER_CONFIRMED)` убран (order остаётся CREATED) | `OrderTxHelper.java:108` | `OrderControllerIntegrationTest...`:76 (`order.getStatus() == CONFIRMED` → CREATED). Outbox-ассерт зелёный — точечность | **KILLED** (1/1) |
| M3.5b-M3 | `OrderService.createOrder`: `txHelper.confirmOrder(...)` убран (нет перехода в CONFIRMED) | `OrderService.java:45` | `OrderControllerIntegrationTest...`:76 (order CREATED, не CONFIRMED — первая проверка после ответа) | **KILLED** (1/1) |

**Итог M3.5b:** GREEN 21/21 → M1 → RED 1 → откат → M2 → RED 1 → откат → M3 → RED 1 → откат → GREEN 21/21. Все три мутации KILLED (точечно). ТЗ 6.2 шаг 4 закрыт. Happy path end-to-end: заказ → каталог → резерв → `CONFIRMED` + outbox `order.created`.

**Тестов в order:** 21 → 21 (переписаны существующие, новых нет).

## M3.5c-1 — order: конверт сообщения по ТЗ 5.8 (08.12.2026)

Закрытие GAP-envelope-format, сторона order. `OutboxService.record` принимает конверт (`messageId`, `correlationId`, `sagaId`, `orderId`, `eventType`, `version`, `timestamp`, `payload`). Payload `order.created` — по ТЗ 5.8 (`{customerId, totalAmount, items}`). `correlationId` — сквозной: `X-Correlation-Id` из controller → `OrderService` → `OrderTxHelper` → outbox; сохраняется в `saga_state.payload` для recovery. `InventoryClient` передаёт `X-Correlation-Id` в header.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.5c-1-M1 | `OrderTxHelper.confirmOrder`: `correlationId` → `null` в `outboxService.record` | `OrderTxHelper.java:142` | `OrderControllerIntegrationTest.createOrder_returns201_..._andPublishesEnvelope`:106 (`envelope.correlationId == expected`) | **KILLED** (1/1) |
| M3.5c-1-M2 | `OrderTxHelper.confirmOrder`: payload → `{orderId, status}` вместо ТЗ 5.8 `{customerId, totalAmount, items}` | `OrderTxHelper.java:137` | `OrderControllerIntegrationTest...`:113 (NPE — `payload.get("customerId")` null) | **KILLED** (1/1) |
| M3.5c-1-M3 | `InventoryClient.reserve`: `.header("X-Correlation-Id", ...)` убран | `InventoryClient.java:34` | `OrderControllerIntegrationTest...`:119 (`INVENTORY_SERVICE.verify` с header → VerificationException) | **KILLED** (1/1) |

**Итог M3.5c-1:** GREEN 22/22 → M1 → RED 1 → откат → M2 → RED 1 → откат → M3 → RED 1 → откат → GREEN 22/22. Все три мутации KILLED (точечно).

**Тестов в order:** 21 → 22 (+1: `createOrder_withoutCorrelationHeader_generatesOne`).

**GAP-envelope-format — сторона order закрыта.** Сторона inventory (конверт + `aggregate_id = orderId`) — M3.5c-2.

## M3.5c-2 — inventory: конверт ТЗ 5.8, батч vs per-item (C), correlationId (09.12.2026)

Закрытие GAP-envelope-format, сторона inventory (вторая треть). Решение C: батч-события `inventory.reserved` (`aggregate_id = orderId`, payload `{orderId, reserveIds}`, для саги) vs per-item `inventory.stock.reserved`/`released` (`aggregate_id = productId`, payload `StockResponse`, для observability). Конверт без `sagaId`, `orderId = null` для per-item. `X-Correlation-Id` на 3 эндпоинтах. Компенсация батча (C): при падении outbox после цикла резервов — `compensateRelease` всех накопленных `reserveIds`.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| M3.5c-2-M1 | `ReserveTxHelper.recordBatchReserved`: `aggregate_id = orderId` → UUID от productId | `ReserveTxHelper.java:49` | `OutboxIntegrationTest.reserveBatch_createsSingleBatchReservedEnvelopeWithOrderId`:145 (`aggregateId == orderId`) | **KILLED** (1/1) |
| M3.5c-2-M2 | `OutboxService.record`: `correlationId` → `null` в конверте | `OutboxService.java:28` | `OutboxIntegrationTest`:82 (per-item), `:148` (батч) — `correlationId` mismatch | **KILLED** (2/2) |
| M3.5c-2-M3 | `StockController.parseCorrelationId`: `return null` (header игнорируется) | `StockController.java:84` | `OutboxIntegrationTest`:82, `:148` — сгенерированный ≠ expected | **KILLED** (2/2) |
| M3.5c-2-M4 | `InventoryService.EVENT_STOCK_RESERVED`: `inventory.stock.reserved` → `inventory.reserved` (коллизия с батчем) | `InventoryService.java:16` | `OutboxIntegrationTest`:76 (per-item eventType), `:139` (батч `hasSize(1)` → 3) | **KILLED** (2/2) |

**Итог M3.5c-2:** GREEN 45/45 → M1 → RED 1 → откат → M2 → RED 2 → откат → M3 → RED 2 → откат → M4 → RED 2 → откат → GREEN 45/45. Все 4 мутации KILLED.

**Тестов в inventory:** 43 → 45 (+2: `reserveBatch_createsSingleBatchReservedEnvelopeWithOrderId`, `reserve_withoutCorrelationHeader_generatesOne`).

**GAP-envelope-format — закрыт полностью** (order M3.5c-1 + inventory M3.5c-2).

## M3.6 — компенсация B полностью: release.command → released → COMPENSATED (10.12.2026)

Третья треть. ТЗ 6.4 шаги 4–6: order пишет `inventory.release.command` в outbox при `COMPENSATING`; inventory consumer отменяет резервы → `inventory.released` через outbox; order consumer → saga `COMPENSATED`, order `CANCELLED`, outbox `order.cancelled`. Идемпотентность — `processed_messages` в обоих сервисах (inventory V6 — таблицы не было, GAP ТЗ 5.4).

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T3-M1 | `OrderTxHelper.markCompensating`: outbox `release.command` отключён (`if (false)`) | `OrderTxHelper.java:111` | `OrderReserveCompensationIntegrationTest.createOrder_whenInventoryReturns409_...`:88 (`outbox hasSize(1)` → 0) | **KILLED** (1/1) |
| T3-M2 | `ReleaseCommandHandler`: `reserve.setStatus(RELEASED)` убран | `ReleaseCommandHandler.java:71` | `ReleaseCommandHandlerIntegrationTest.handle_releasesReserves_...`:72 (`status == RELEASED` → ACTIVE) | **KILLED** (1/1) |
| T3-M3 | `InventoryReleasedHandler`: `txHelper.markCompensated` убран | `InventoryReleasedHandler.java:48` | `InventoryReleasedHandlerIntegrationTest.handle_marksSagaCompensated_...`:74 (saga не COMPENSATED), `handle_duplicateMessage`:98 (outbox пуст) | **KILLED** (2/2) |
| T3-M4a | `ReleaseCommandHandler`: `existsById` → `false` (идемпотентность off) | `ReleaseCommandHandler.java:56` | `ReleaseCommandHandlerIntegrationTest.handle_duplicateMessage_isIdempotent` | **KILLED** (1/1) |
| T3-M4b | `InventoryReleasedHandler`: `existsById` → `false` | `InventoryReleasedHandler.java:42` | `InventoryReleasedHandlerIntegrationTest.handle_duplicateMessage_isIdempotent` | **KILLED** (1/1) |

**Итог M3.6:** GREEN 71/71 → 5 мутаций → 5 RED (по 1–2) → откаты → GREEN 71/71. Все KILLED.

**Тестов:** order 22 → 24 (+2), inventory 45 → 47 (+2). Итого 71.

## M3.7 — recovery D: stale RESERVED sagas auto-complete (11.12.2026)

ТЗ 6.6, шаг 4: recovery-задача находит саги в `RESERVED` старше 5 мин и завершает (`confirmOrder` → saga `COMPLETED`, order `CONFIRMED`, outbox `order.created`). `correlationId` — из `saga.payload` (сохранён в `markReserved`). SRP: `RecoveryHandler` (логика) + `RecoveryScheduler` (`@ConditionalOnProperty` + `@Scheduled`). Идемпотентность: после `confirmOrder` сага уже `COMPLETED` → повторный тик не находит.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T4-M1 | `RecoveryHandler`: `cutoff = now().minusMinutes(thresholdMinutes)` → `now().plusHours(1)` (все RESERVED «состарены») | `RecoveryHandler.java:39` | `RecoveryHandlerIntegrationTest.recoverStale_skipsFreshReservedSaga`:82 (`recovered == 0` → 1) | **KILLED** (1/1) |
| T4-M2 | `RecoveryHandler`: `txHelper.confirmOrder(...)` убран | `RecoveryHandler.java:45` | `recoverStale_completesStaleReservedSaga`:67 (saga не COMPLETED), `recoverStale_isIdempotent`:95 (outbox пуст) | **KILLED** (2/2) |
| T4-M3 | `RecoveryHandler`: поиск по статусу `RESERVED` → `COMPLETED` (не тот статус) | `RecoveryHandler.java:40` | `recoverStale_completesStaleReservedSaga`:65 (`recovered == 1` → 0), `recoverStale_isIdempotent`:96 (outbox пуст) | **KILLED** (2/2) |

**Итог M3.7:** GREEN 27/27 → 3 мутации → 3 RED → откаты → GREEN 27/27. Все KILLED.

**Тестов:** order 24 → 27 (+3: completes stale, skips fresh, idempotent).

## M3.8 — Resilience4j: retry, circuit breaker, timeout (12.12.2026)

ТЗ 6.5 + 6.8. Retry (2×, backoff 100/200ms) + CircuitBreaker (50%/10→10s) через Resilience4j на `ProductClient`/`InventoryClient`. Timeout (1s/2s) — через `ClientHttpRequestFactory.setReadTimeout` (TimeLimiter не подходит для sync, решение 11.12). Fallback пробрасывает бизнес-исключения (`ProductNotFoundException`, `PartialReserveException`), оборачивает только технические в `ProductUnavailableException`/`InventoryUnavailableException` → `OrderService` → `markFailed`/`markCompensating` → 503. Тест сценария 6.5: WireMock delay 3.5s → timeout → retry → fallback → COMPENSATING → outbox `release.command`.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T5-M1 | `InventoryClient`: `@Retry` убран (нет повтора при timeout) | `InventoryClient.java:37` | `OrderInventoryTimeoutCompensationIntegrationTest`:83 (`verify(2)` → 1 вызов) | **KILLED** (1/1) |
| T5-M2 | `InventoryClient.reserveFallback`: rethrow `PartialReserveException` убран (бизнес-ошибка → 503) | `InventoryClient.java:75` | `OrderReserveCompensationIntegrationTest`:75 (409→503), `:107` (reserveIds не распарсились) | **KILLED** (2/2) |
| T5-M3 | `InventoryClient`: `setReadTimeout(2000)` → `30000` (timeout не срабатывает) | `InventoryClient.java:32` | `OrderInventoryTimeoutCompensationIntegrationTest`:69 (200 вместо 503) | **KILLED** (1/1) |

**Итог M3.8:** GREEN 28/28 → 3 мутации → 3 RED → откаты → GREEN 28/28. Все KILLED.

**Тестов:** order 27 → 28 (+1: сценарий 6.5).

**ТЗ 6.5 — закрыт. Компенсации: A ✅, B ✅, C ✅, D ✅ — все 4. Критерий M3 (ТЗ 8.3) выполнен.**

## M4 — notification-service: Kafka consumer + port/adapter sender (15.12.2026)

ТЗ 5.5, 6.2 шаг 5. Consumer `order.created` + `order.cancelled` → `OrderNotificationHandler` → `NotificationSender` (port) → `LoggingNotificationSender` (adapter). БД нет, дубли допустимы (ТЗ 6.7). Архитектурный апгрейд: прямой `log.info` → порт/адаптер (OCP/DIP — новый канал post-MVP без правки handler).

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T6-M1 | `OrderNotificationHandler`: `sender.send(...)` отключён (`if (false)`) | `OrderNotificationHandler.java:41` | `OrderNotificationHandlerTest`:44 (created), `:66` (cancelled), `NotificationConsumerKafkaIntegrationTest`:40 — `WantedButNotInvoked` | **KILLED** (3/3) |
| T6-M2 | `OrderNotificationHandler`: `data.put("customerId", ...)` убран | `OrderNotificationHandler.java:33` | `OrderNotificationHandlerTest`:49 (created), `NotificationConsumerKafkaIntegrationTest`:45 — `AssertionError` (data без customerId) | **KILLED** (2/2) |
| T6-M3 | `OrderNotificationHandler`: `order.created` → `order.cancelled` (ветки перепутаны) | `OrderNotificationHandler.java:32` | `OrderNotificationHandlerTest`:44 (created), cancelled-тест, `NotificationConsumerKafkaIntegrationTest`:40 | **KILLED** (3/3) |
| T6-M4 | `OrderNotificationHandler`: `metrics.recordSent(eventType)` убран (метрика не инкрементится) | `OrderNotificationHandler.java:45` | `OrderNotificationHandlerTest`:55 (created), `:75` (cancelled) — `WantedButNotInvoked` на `recordSent` | **KILLED** (2/2) |

**Итог M4:** GREEN 4/4 → 4 мутации → 4 RED → откаты → GREEN 5/5 (после добавления метрики). Все KILLED.

**Тестов:** notification 0 → 5 (3 unit handler + 1 Kafka + 1 metrics).

## M5a-1 — correlationId в MDC + JSON-логи (ECS) на 4 сервисах (17.12.2026)

Первый подшаг M5 (Observability). `CorrelationIdFilter` (`OncePerRequestFilter`, `@Order(HIGHEST_PRECEDENCE)`) — header `X-Correlation-Id` → MDC `correlationId` → cleanup в `finally`; без header — генерируется UUID. `logging.structured.format.console=ecs` (встроенный Spring Boot 3.5, без logstash-encoder) — JSON-логи, MDC-поля попадают в JSON → поиск по `correlationId` в Loki (M5c). Фильтр на всех 4 сервисах.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T7-M1 | `CorrelationIdFilter`: `MDC.put(MDC_KEY, correlationId)` убран | `CorrelationIdFilter.java:31` (order) | `CorrelationIdFilterTest`:43 (withHeader), `:63` (withoutHeader) — `AssertionError` (MDC пуст) | **KILLED** (2/2) |
| T7-M2 | `CorrelationIdFilter`: `MDC.remove(MDC_KEY)` в finally убран (утечка MDC между запросами) | `CorrelationIdFilter.java:35` (order) | `CorrelationIdFilterTest`:44, `:65`, `:82` (clearsMdcInFinally) — `AssertionError` (MDC не пуст после chain) | **KILLED** (3/3) |

**Итог M5a-1:** GREEN 31/31 (order) → 2 мутации → 2 RED → откаты → GREEN 31/31. Все KILLED.

**Тестов:** order 28 → 31 (+3: `CorrelationIdFilterTest`). Всего по проекту: 101 (order 31 + inventory 47 + product 18 + notification 5).

## M5a-2 — product в сквозную цепочку + контроллеры из MDC (19.12.2026)

Второй подшаг M5a. `ProductClient` читает `correlationId` из MDC (thread-local, синхронный вызов) и шлёт `X-Correlation-Id` в product-service — сквозная цепочка HTTP→MDC→product. `OrderController` и `StockController` (×3) читают `correlationId` из MDC (`UUID.fromString(MDC.get("correlationId"))`) вместо ручного парсинга `@RequestHeader` — дублирование убрано, `parseCorrelationId` удалён.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T8-M1 | `ProductClient.getProduct`: `.headers(h -> h.set("X-Correlation-Id", ...))` убран | `ProductClient.java:35` | `OrderControllerIntegrationTest`:123 — `PRODUCT_SERVICE.verify(getRequestedFor(...).withHeader(...))` → `VerificationException` | **KILLED** (1/1) |
| T8-M2 | `OrderController.create`: `MDC.get("correlationId")` → `null` (`UUID.fromString(null)` → NPE) | `OrderController.java:32` | `OrderControllerIntegrationTest`:83 (created → 500 вместо 201), `:141` (withoutHeader) | **KILLED** (2/2) |

**Итог M5a-2:** GREEN 31/31 (order) + 47/47 (inventory) → 2 мутации → 2 RED → откаты → GREEN 31+47. Все KILLED.

**Тестов:** без изменений (order 31, inventory 47) — существующие тесты покрыли; добавлен `PRODUCT_SERVICE.verify` в `OrderControllerIntegrationTest`.

## M5a-3 — notification MDC из конверта Kafka (19.12.2026)

Третий подшаг M5a. `OrderNotificationHandler.handle()` ставит `MDC.put("correlationId", correlationId)` из конверта (поле `envelope.get("correlationId")`, канон ТЗ 5.8), cleanup `MDC.remove` в `finally`. Kafka-ветка — фильтр не участвует, MDC ставит handler.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T9-M1 | `OrderNotificationHandler`: `MDC.put("correlationId", ...)` убран | `OrderNotificationHandler.java:33` | `OrderNotificationHandlerTest`:114 (`handle_setsMdcDuringSend_andClearsAfter`) — `AssertionFailedError` (`mdcDuringSend.get() = null`) | **KILLED** (1/1) |
| T9-M2 | `OrderNotificationHandler`: `MDC.remove` в finally убран (утечка MDC между сообщениями Kafka) | `OrderNotificationHandler.java:51` | `OrderNotificationHandlerTest`:115 — `AssertionFailedError` (`MDC.get ≠ null` после handle) | **KILLED** (1/1) |

**Итог M5a-3:** GREEN 6/6 (notification) → 2 мутации → 2 RED → откаты → GREEN 6/6. Все KILLED.

**Тестов:** notification 5 → 6 (+1: `handle_setsMdcDuringSend_andClearsAfter`). Всего по проекту: 102 (order 31 + inventory 47 + product 18 + notification 6).

## M5b-1 — saga_state_count{status} + outbox_unpublished_count (20.12.2026)

Четвёртый подшаг M5 (Observability). ТЗ 7.5: `saga_state_count{status}` (gauge), `outbox_unpublished_count` (gauge). Enum `SagaStatus` (C — архитектурный выбор, `@Enumerated(EnumType.STRING)`). `SagaMetrics` (order) — 7 gauge по `SagaStatus.values()`, тег `status`. `OutboxMetrics` (order + inventory) — 1 gauge без тегов.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T10-M1 | `SagaMetrics`: `.tag("status", status.name())` убран | `SagaMetrics.java:27` | `SagaMetricsTest.register_...`:46, `gaugeReflects...`:57 — `AssertionError` / NPE | **KILLED** (2/2) |
| T10-M2 | `SagaMetrics`: `if (status == SagaStatus.COMPENSATING) continue;` (статус пропущен) | `SagaMetrics.java:26` | `SagaMetricsTest.register_...`:46 — `AssertionError` | **KILLED** (1/1) |
| T10-M3 | `OutboxMetrics` (order): `.register(registry);` → `;` (gauge не в реестре) | `OutboxMetrics.java:26` | `OutboxMetricsTest` (order):33, :42 — `AssertionError` / NPE | **KILLED** (2/2) |
| T10-M4 | `OutboxMetrics` (inventory): `.register(registry);` → `;` | `OutboxMetrics.java:26` | `OutboxMetricsTest` (inventory):33, :42 — `AssertionError` / NPE | **KILLED** (2/2) |

**Замечание:** первая попытка T10-M3 (удаление `.register(registry);` из chain) — `compileJava FAILED` (`';' expected`), не RED. Урок — errors-log: мутация в builder-chain — заменять на `;`, не удалять.

**Итог M5b-1:** GREEN 35/35 (order) + 49/49 (inventory) → 4 мутации → 4 RED → откаты → GREEN 35+49. Все KILLED.

**Тестов:** order 31 → 35 (+4: SagaMetricsTest ×2, OutboxMetricsTest ×2); inventory 47 → 49 (+2: OutboxMetricsTest ×2). Всего по проекту: 102 → 108 (order 35 + inventory 49 + product 18 + notification 6).

## M5b-2 — saga_compensations_total{reason} (21.12.2026)

Пятый подшаг M5. ТЗ 7.5: counter `saga_compensations_total{reason}`. `SagaCompensationMetrics` (order) — `Counter` с тегом `reason`. `OrderService` инкрементит в двух `catch`: `partial_reserve` (`PartialReserveException`) и `inventory_unavailable` (`InventoryUnavailableException`) — после `markCompensating`, перед `throw`.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T11-M1 | `SagaCompensationMetrics`: `.tag("reason", reason)` убран | `SagaCompensationMetrics.java:21` | `SagaCompensationMetricsTest`:30 — `AssertionError` (counter без тега не найден) | **KILLED** (1/1) |
| T11-M2 | `SagaCompensationMetrics`: `.increment();` → `;` (counter не инкрементится) | `SagaCompensationMetrics.java:23` | `SagaCompensationMetricsTest`:31 — `AssertionFailedError` (`count 0.0` вместо `2.0`) | **KILLED** (1/1) |
| T11-M3 | `OrderService`: `recordCompensation("partial_reserve")` убран | `OrderService.java:53` | `OrderServiceTest`:69 — `WantedButNotInvoked` | **KILLED** (1/1) |
| T11-M4 | `OrderService`: `recordCompensation("inventory_unavailable")` убран | `OrderService.java:58` | `OrderServiceTest`:90 — `WantedButNotInvoked` | **KILLED** (1/1) |

**Итог M5b-2:** GREEN 39/39 (order) → 4 мутации → 4 RED → откаты → GREEN 39/39. Все KILLED.

**Тестов:** order 35 → 39 (+4: `SagaCompensationMetricsTest` ×1, `OrderServiceTest` ×3). Всего по проекту: 108 → 112 (order 39 + inventory 49 + product 18 + notification 6).

## M5c-3a — MDC в Kafka-хендлерах order + inventory (23.12.2026)

Подшаг M5c-3 (перед Loki). GAP O2: в логах Kafka-ветки `correlationId` отсутствовал — `InventoryReleasedHandler` (order) и `ReleaseCommandHandler` (inventory) не ставили MDC (фильтр — HTTP-only). По образцу M5a-3 (notification): `MDC.put("correlationId", correlationId.toString())` из конверта, cleanup `MDC.remove` в `finally`.

| # | Мутация | Файл:строка | Поймали тесты | Статус |
|---|---|---|---|---|
| T12-M1 | `InventoryReleasedHandler` (order): `MDC.put` убран | `InventoryReleasedHandler.java:41` | `InventoryReleasedHandlerTest`:66 — `AssertionFailedError` (`mdcDuring = null`) | **KILLED** (1/1) |
| T12-M2 | `InventoryReleasedHandler` (order): `MDC.remove` убран | `InventoryReleasedHandler.java:60` | `InventoryReleasedHandlerTest`:67, :83 — `AssertionFailedError` (MDC не null после handle) | **KILLED** (2/2) |
| T12-M3 | `ReleaseCommandHandler` (inventory): `MDC.put` убран | `ReleaseCommandHandler.java:55` | `ReleaseCommandHandlerTest`:61 — `AssertionFailedError` (`mdcDuring = null`) | **KILLED** (1/1) |
| T12-M4 | `ReleaseCommandHandler` (inventory): `MDC.remove` убран | `ReleaseCommandHandler.java:89` | `ReleaseCommandHandlerTest`:62 — `AssertionFailedError` (MDC не null) | **KILLED** (1/1) |

**Итог M5c-3a:** GREEN order 41/41 + inventory 50/50 → 4 мутации → 4 RED → откаты → GREEN. Все KILLED.

**Тестов:** order 39 → 41 (+2: `InventoryReleasedHandlerTest`), inventory 49 → 50 (+1: `ReleaseCommandHandlerTest`). Всего: 112 → 115 (order 41 + inventory 50 + product 18 + notification 6).