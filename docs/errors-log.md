# Журнал ошибок — order-saga

**Проект:** order-saga — OMS Transactional Core
**Создан:** 14.11.2026
**Статус:** живой документ

## Правила ведения

- Каждый случай — запись: ситуация / урок.
- Урок конкретный, проверяемый. Не «быть внимательнее», а «открыть файл до действия».
- Пополняется в момент, когда случай произошёл.

## M0 — Foundation

| Дата | Ситуация | Урок |
|---|---|---|
| 14.11.2026 | `kafka-topics.sh: not found` в healthcheck | В официальном образе скрипт в `/opt/kafka/bin/`, а не в `PATH`. Проверять через `docker exec ... ls /path` |
| 14.11.2026 | `--force-recreate` не применил новый healthcheck | `docker compose rm -sf <service>; docker compose up -d <service>` — надёжнее |
| 14.11.2026 | YAML: `volumes:` съехал внутрь `order-service` | `volumes:` — корневой ключ (0 пробелов), сосед `services:`. VS Code автоотступает; проверять `Home` в строке |
| 14.11.2026 | Двойной `test:` в одном `healthcheck` | YAML берёт последнее значение. `grep -n "kafka-topics"` после правки — факт |
| 14.11.2026 | Правка визуально правильная, `grep` показывает старое | Save (`Ctrl+S`) ≠ визуальная правка в буфере. Проверять с диска (`grep`, `Get-Content`) |
| 14.11.2026 | Локальный Windows-путь в `gradle.properties` | Ломает Linux CI (`Java home supplied is invalid`). Только `JAVA_HOME` |
| 14.11.2026 | `./gradlew: Permission denied` в CI (exit 126) | `git update-index --chmod=+x gradlew` — бит в git, не только на диске |
| 14.11.2026 | `JAVA_HOME` = `...\bin\java.exe` | `JAVA_HOME` — корень JDK (`...\jdk-21.0.11`), не бинарник |
| 14.11.2026 | `Ctrl+S` перепутан с `git commit` | Commit — снимок в истории; Docker и bash читают диск. Save первичен |
| 14.11.2026 | PowerShell: `&&` — ошибка `Лексема "&&" не является...` | PS 5.1 не поддерживает `&&`. Использовать `;` или `if ($?) { }` |
| 14.11.2026 | `wc`, `head`, `tail` в PowerShell — `не распознано` | Это bash-команды. PS-эквиваленты: `(Get-Content X).Count`, `Get-Content X -TotalCount N`, `-Tail N` |

## M1 — product-service

| Дата | Ситуация | Урок |
|---|---|---|
| 16.11.2026 | Word → markdown: потеряны 8 fence-открытий, 9 закрытий, 49 заголовков (`##`/`###`), табы в таблицах остались | После вставки из Word проверить `Select-String '```'` (число fence) и `Select-String "`t"` (число табов). Восстановление: fence-открытие — regex `^(text\|sql\|json)$`; заголовки — `^(Раздел \d+\.)` → `## $1`; подразделы — `^(\d+\.\d+\. )` → `### $1`; таблицы с табами — обернуть в ` ```text `-блоки (≥2 строк с табом подряд) |
| 16.11.2026 | `Set-Content -Encoding UTF8` в PowerShell 5.1 добавил BOM (`п»ї# ...` в первой строке) — `git diff` с шумом | Для чистого UTF-8: `[System.IO.File]::WriteAllText($path, $c, (New-Object System.Text.UTF8Encoding($false)))`. BOM виден в `git diff` первой строкой — проверять после каждого PS-скрипта, пишущего в файл |
| 16.11.2026 | Термины backtick / fence / pipe / "наклонная одинарная" — каждый раз уточняли, что нажимать | В командах указывать клавишу (Ё, слева от 1) и визуальный образ. "Наклонная одинарная" (Ё) = backtick. Не путать с "одинарной кавычкой" (Э) — это разные символы, только backtick экранирует HTML и открывает код |
| 17.11.2026 | Testcontainers 1.21.0 не стартует с Docker 29 (API 1.56): `ContainerFetchException` / `IllegalStateException at DockerClientProviderStrategy` | Spring Boot 3.5.0 BOM жёстко фиксирует Testcontainers 1.21.0. Переопределить: `ext["testcontainers.version"] = "1.21.4"` в build.gradle.kts (ext-свойство > BOM). Проверка фактом: `./gradlew :product-service:dependencies --configuration testRuntimeClasspath | Select-String "testcontainers:testcontainers"` — версия без `-> 1.21.0` |
| 17.11.2026 | `Get-Content` в PS 5.1 показывает mojibake (`Р–СѓСЂРЅР°Р»` вместо `Журнал`) для UTF-8 без BOM | PS 5.1 читает по умолчанию в ANSI. Читать с явным encoding: `[System.IO.File]::ReadAllText($path, [System.Text.Encoding]::UTF8)` или `Get-Content -Encoding UTF8`. Файл может быть цел — сломан только дисплей. Не перезаписывать до проверки |
| 17.11.2026 | `.Replace()` с многострочным шаблоном не нашёл код (M6, первый провал): файл CRLF (`\r\n`), в PS-строке LF (`` `n ``) | Сверять CRLF/LF до `.Replace`. Надёжнее `-replace '(?m)^(\s*)...'` — regex не зависит от `\r`. Факт: `Select-String "MUTATION"` после правки |
| 17.11.2026 | Склейка команд: `git log -1 origin/mastergit status --short` → `fatal: ambiguous argument 'origin/mastergit'` | PS 5.1 склеивает при вставке из буфера. Вставлять блоками по 1–3, проверять вывод. `fatal: ambiguous argument` с «хвостом» = склейка |
| 18.11.2026 | Ложное «мутация не легла» (M6): replace записал `/* M6a */`, grep искал `MUTATION M6` — пусто | **Grep-паттерн = строка из replace буква в букву.** Перед выводом «не легло» — сверить: что записано vs что ищем. Разведка `-split`/`IndexOf` по файлу — факт |
| 19.11.2026 | `ParserError: Непредвиденная лексема "ы"` (M10-запись): `unit'ы` внутри `'...'` — апостроф закрыл строку | В PS 5.1 апостроф внутри `'...'` ломает строку. Варианты: `unit''ы` (двойной), `"..."`, или here-string `@'...'@`. Проверять `$line.Length` перед WriteAllText |

## M2 — inventory-service

| Дата | Ситуация | Урок |
|---|---|---|
| 20.11.2026 | `@Testcontainers` + `@Container` в abstract-классе — не singleton: два наследника → контейнер перезапускается, `@ServiceConnection` запоминает адрес первого → `Hikari total=0`, `ConnectException`, 30s таймаут × 7 тестов (4m13s) | Для shared-контейнера: убрать `@Testcontainers`/`@Container`, `static { POSTGRES.start(); }` — один контейнер на JVM. Время: 4m13s → 30s. Симптом: `Hikari total=0` + `ConnectException` — смотреть порт, не SQL |
| 22.11.2026 | Первый integration-suite в прогоне — 50–70s (IdempotencyKeyRepository: 69.6s, 53.9s, 51.1s), остальные 0.1–1.4s. Подозрение на баг | Норма: первый suite платит за singleton `POSTGRES.start()` — Docker pull (если нет в кэше) + Flyway V1+V2+V3 + healthcheck + JVM warmup. Не баг. Реальная скорость тестов — по **второму** прогону. Для проверки: `--rerun-tasks` + сравнить время suite 1 и suite 2 |
| 22.11.2026 | `:inventory-service:test UP-TO-DATE` — прогон 5s, XML не изменился (69.6s), ложный вывод «гипотеза не подтвердилась» | `UP-TO-DATE` = Gradle **не запускал** тесты, XML — от прошлого прогона. Для проверки времени/гипотезы — `--rerun-tasks` (или `cleanTest test`). Иначе смотришь на старый факт |

| 24.11.2026 | `KafkaTestUtils.consumerProps(..., boolean)` — выдуманная сигнатура | Реальные: `(String, String, EmbeddedKafkaBroker)` и `(String, String, String)`. Порядок: `(group, autoCommit, bootstrapServers)`. Проверять сигнатуру фактом (javap / IDE / исходники) до запуска — компилятор единственный арбитр |
| 24.11.2026 | `KafkaTestUtils.consumerProps("grp","false",bootstrap)` — `enable.auto.commit` получил `PLAINTEXT://...` | Хелпер вслепую — риск. Ручная `Map<String,Object>` с `ConsumerConfig.*` — каждый параметр по имени. Читаемо, без сюрпризов, легко отладить |
| 24.11.2026 | `PullPolicy.neverPull()` — нет такого метода в Java Testcontainers 1.21.4 (перенёс синтаксис из Node.js) | `ImagePullPolicy` — функциональный интерфейс → лямбда `image -> false`. Плюс глобально `systemProperty("testcontainers.image.pull","never")` в `tasks.test`. Не переносить API из другого языка по памяти |
| 24.11.2026 | `ContainerFetchException` + 9 мин при локально существующем `cp-kafka:7.6.1` | Это таймаут `RemoteDockerImage.resolve()` (2 мин), не скачивание. Лечение: `withImagePullPolicy(image -> false)` + `testcontainers.image.pull=never`. Время: 9 мин → 44s. Симптом: `ConditionTimeoutException` без явной причины в консоли — читать XML |
| 25.11.2026 | `-replace 'a','b' + "`n" + 'c'` → `BadReplaceArgument (4 elements)` — PS парсит `+` и `,` в `-replace` неинтуитивно | `.Replace()` (метод) для точных строк, или обернуть конкатенацию в скобки. `-replace` — только для regex, не для литералей |
| 25.11.2026 | `Select-String 'Outbox publish failed'` → ложная тревога: WARN из `OutboxRelayUnitTest` (failure-path тест) | Grep-паттерн ≠ диагноз. Смотреть suite/test/уровень лога. «Нашлось» ≠ «баг» |
| 25.11.2026 | Мутация 1→1, откат по склейке `MUTATION...;` не нашёл (2 строки: комментарий + `;`) | Откат — индексно, с проверкой следующей строки. Не regex по склейке |
| 25.11.2026 | `@ActiveProfiles("test")` на abstract — наследники подхватывают | Test-properties в `src/test/resources/application-test.properties`, один раз на базе |

## Мета — уроки процесса

| Дата | Ситуация | Урок |
|---|---|---|
| 25.11.2026 | ПАМЯТКА v6 приписала коммиту f67f3f1 «4 урока 25.11», реально — 4 урока 24.11 (Kafka/Testcontainers). 4 урока 25.11 в репо отсутствуют | ПАМЯТКА сверяется с репо (`git show <hash> -- <file>`) перед записью. Память чата ≠ факт репо |

| 27.11.2026 | CI #48 (c43962b, A5.3) красный: `ContainerLaunchException` → `NotFoundException` в `GenericContainer.java:556`, `ExceptionInInitializerError` в `AbstractKafkaIntegrationTest`. 34 теста, 1 failed (только Kafka) | `withImagePullPolicy(image -> false)` в CI рубит pull: образа `cp-kafka:7.6.1` нет в кэше раннера → Docker 404. Локально `false` спасал от resolve-таймаута (Docker 29), в CI — топит. Решение: `image -> System.getenv("CI") != null` (CI: pull, локально: never). `systemProperty("testcontainers.image.pull","never")` в `tasks.test` — ложный рычаг, не работал (Postgres поднимался без явного pull), удалён. Проверка до push: `docker image rm` + `$env:CI='true'` + прогон |
| 27.11.2026 | Локальный `BUILD SUCCESSFUL` после A5.1 → push → CI #49/#50/#51 красные. Шаг объявлен закрытым преждевременно | Локальный GREEN ≠ CI GREEN. Проверка Actions после push — часть ритуала сверки, не опция. Шаг не закрыт по 4×4, пока CI не зелёный (ТЗ 4.8) |
| 27.11.2026 | `git log --since=14.11.2026` → `fatal: bad revision` | Git ждёт ISO 8601 (`YYYY-MM-DD`), не `DD.MM.YYYY`. `--since=2026-11-14 --until=2026-11-20` |
| 28.11.2026 | `git checkout -- GlobalExceptionHandler.java` стёр фикс GAP-400 (`handleMalformedJson`), потому что фикс был в рабочей копии, а не в коммите. Тест остался, handler пропал → ложный RED | `git checkout -- <file>` откатывает к HEAD, не «к последнему сохранению». Если в файле есть незакоммиченные нужные правки — откат только через `ReadAllLines` (вернуть строку на место), не `git checkout`. Перед откатом: `git diff <file>` — факт, что теряем |
| 01.12.2026 | `git add <file>` сделан ДО переписывания файла, потом файл переписан → коммит `f38dcc6` взял старую версию (без `@Disabled`), CI #64 красный. Исправлено коммитом `e62a5d7` | `git add` — снимок на момент вызова. После любой правки файла — `git add` заново. Правило: `git add -A` перед commit + `git status --short` для проверки staged vs unstaged |
| 01.12.2026 | `-split "`r?`n"` + `-join "`r`n"` на backlog.md: backtick в двойных кавычках PS = escape. ` `t` → TAB, ` `a` → BEL, ` `r` → CR (разрыв строки). Строка `stock/total_quantity` превратилась в `stock/  otal_quantity` + разрыв | Backtick в PS-строке — escape-символ ТОЛЬКО в двойных кавычках `"..."`. В `'` и `@'@` — литерал. Для regex/replace с backtick — single-quote или here-string `@'@`. Если файл содержит backtick — `ReadAllLines`/`WriteAllLines` вместо `-split/-join` с `"..."` |

## Мета-уроки (06.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 06.12.2026 | Долг `inventory 18.11` в backlog ссылался только на ПАМЯТКУ v6 (внутренний документ, вне git). В errors-log за 18.11 записан другой урок (M6 product-service). Формулировка не подтверждалась репо | Долг без источника в репо (только ПАМЯТКА) — переформулировать по факту перед закрытием. ПАМЯТКА ≠ источник истины. Проверка: `git log --since --until` за период долга |

## M3.4.5 — уроки outbox-model A (06.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 06.12.2026 | `OutboxRelayKafkaIntegrationTest`: `assertThat(record.value()).isEqualTo(payload)` — RED. `OutboxIntegrationTest`: `contains("\"reservedQuantity\":30")` — RED. Причина общая: `payload JSONB` при roundtrip через PostgreSQL нормализуется (пробел после `:`, порядок ключей по длине+алфавиту). Багов в коде нет | **Сравнение JSONB-полей со строкой «байт в байт» запрещено.** JSONB нормализует whitespace + порядок ключей. Сравнивать через парсинг: `new ObjectMapper().readTree(a).isEqualTo(readTree(b))` или `get("field").asInt()`. Потребители Kafka парсят JSON — нормализация для них эквивалентна |
| 06.12.2026 | `compileTestJava` RED: `ObjectMapper.readTree` — `unreported exception JsonProcessingException; must be caught or declared`. Добавил `readTree`, но `throws Exception` — не везде (в `OutboxRelayKafkaIntegrationTest` забыл, в `OutboxIntegrationTest` — добавил) | `ObjectMapper.readTree` / `writeValueAsString` бросают checked `JsonProcessingException`. Метод теста обязан `throws Exception` (или обёртка try/catch). Правило: **мутация должна компилироваться** + **правка в нескольких файлах — проверять КАЖДЫЙ** |

## M3.5a — уроки outbox-relay в order (07.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 07.12.2026 | `WriteAllText` в `order-service/src/test/.../service/OutboxRelayUnitTest.java` → `DirectoryNotFoundException`. В order тестовая подпапка `service` не существовала (в inventory была — копировал паттерн, но не структуру) | Перед `[System.IO.File]::WriteAllText` — проверять/создавать директорию: `if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Path $dir -Force }`. Паттерн из inventory ≠ структура order |
| 07.12.2026 | В плане M3.5a назвал «10 новых тестов» (3 repo — ошибся, на самом деле 3, арифметика: 3+4+3+1=11). XML-сверка показала `TOTAL = 21` (10 старых + 11 новых) | Число тестов — **по XML-сверке**, не по памяти и не по ручному счёту в плане. План — гипотеза, XML — факт |

## M3.5b — уроки confirmOrder (07.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 07.12.2026 | `OrderTxHelper.java`: вставка `confirmOrder` через `.Replace` с паттерном `"    @Transactional`r`n    public void markCompensating"` — метод не вставился. Файл LF, в паттерне CRLF — не совпало. Урок M3.4.5 повторился | **Правило подтверждено:** вставка целых методов/блоков — через `ReadAllLines` + `Insert` по индексу (поиск якоря `-match`, вставка перед/после), **не** `.Replace` со строкой. `.Replace` — только для одной строки без переносов. Для многострочного — `ReadAllLines` |

## M5a-3 — уроки (19.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 19.12.2026 | `[System.IO.File]::ReadAllLines('notification-service\...')` в PS 5.1 → `DirectoryNotFoundException` (`C:\Windows\system32\notification-service\...`). Каскад: `IndexOf` на null → `NullArray` → `WriteAllText` тоже мимо | `Set-Location` меняет PS-локацию, но **не** `Environment.CurrentDirectory` (.NET). Для `[System.IO.File]::*` — только абсолютный путь: `Join-Path $PWD.Path '...'`. То же для `WriteAllText`. |
| 19.12.2026 | `Get-Content docs\*.md` без `-Encoding UTF8` → мохибейк (`РІРјРµСЃС‚Рѕ`, `вЂ"` вместо `—`). `[Console]::OutputEncoding=UTF8` не помог | **Повтор 17.11.2026** — решение то же: `-Encoding UTF8` в каждой команде чтения файла (или `[System.IO.File]::ReadAllLines($f, [Text.Encoding]::UTF8)`). `[Console]::OutputEncoding` влияет только на вывод в консоль. |

## Catch-up — уроки M3.8–M5a-2 (20.12.2026)

Восстановлено по факту кода (проверка 20.12.2026: код этапа на месте). Дубликаты с существующими записями — не повторяются. Формат: `| Дата | Ситуация | Урок |`.

| Дата | Ситуация | Урок |
|---|---|---|
| 11.12.2026 | M3.8: Resilience4j `TimeLimiter` не работает с sync-вызовами | Timeout — через HTTP client (`SimpleClientHttpRequestFactory.setReadTimeout/setConnectTimeout`), не `TimeLimiter`. Retry — 2× + original = 3 попытки. Fallback пробрасывает бизнес-исключения (`instanceof` → rethrow), иначе 404/409 → 503 (регресс, пойман 3 RED) |
| 15.12.2026 | M4: BOM от `Set-Content -Encoding UTF8` → Java compile `illegal character: '\ufeff'` (новый симптом, не git diff как 16.11) | Для source — только `WriteAllText(..., UTF8Encoding($false))`. BOM-проверка: `Get-Content -Encoding Byte -TotalCount 3` → `239,187,191` |
| 15.12.2026 | M4: `@InjectMocks` не инжектит не-mock зависимость (`ObjectMapper` = null → NPE) | `@BeforeEach` с явным `new OrderNotificationHandler(sender, metrics, new ObjectMapper())` |
| 15.12.2026 | M4: Микрометр — UUID-теги = безграничная кардинальность → Prometheus деградирует | Тег только низкой кардинальности (`event_type`), не `orderId`/`correlationId`. Бизнес-метрика — в сервисном слое (handler), не в адаптере |
| 17.12.2026 | M5a-1: MDC thread-local — утечка между запросами / сообщениями Kafka | `MDC.put` + `MDC.remove` в `finally` обязателен. `@Order(HIGHEST_PRECEDENCE)` — фильтр первым в цепочке |

**Факт кода (20.12.2026):** `OrderNotificationHandlerTest.java:34` — явный `new`; `BOM files: 0` по `notification-service\src`; `NotificationMetrics.java:21` `.tag("event_type", eventType)`; `ProductClient.java:25` `setReadTimeout(1000)`, `InventoryClient.java:32` `setReadTimeout(2000)`, `TimeLimiter` в коде нет; `CorrelationIdFilter.java:31,35` ×4 + `OrderNotificationHandler.java:33,51` — `MDC.put`/`MDC.remove`.

## M5b-1 — уроки (20.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 20.12.2026 | T10-M3: мутация «убрать `.register(registry);`» из builder-chain → `compileJava FAILED` (`';' expected`). Не RED — compile error | Мутация в builder-chain — **не удалять** последний вызов, а **заменять на `;`** (statement завершён, gauge создан, но не зарегистрирован). Правило 10 ПАМЯТКИ: мутация должна компилироваться — проверять мысленно до прогона |
| 20.12.2026 | В одном сообщении дал две версии команды (revert T10-M1 «после Gauge.builder» и поправку «перед .register»). Туди вставил первую — функционально идентично, байт-в-байт нет | Не давать две версии команды в одном сообщении — только финальную. Если поправка — явно: «первую не выполнять» |
| 20.12.2026 | Поиск «callers» `findByStatusAndUpdatedAtBefore` — 2 совпадения: декларация в `SagaStateRepository` + вызов в `RecoveryHandler`. STOP сработал (защита), но счёт ложный | Для поиска вызовов — regex с `\.` (`\.findByStatusAndUpdatedAtBefore\(`) — отличает вызов от декларации |
| 20.12.2026 | `:order-service:test :inventory-service:test` одним прогоном → `Gradle build daemon disappeared unexpectedly` (память: 2 модуля + Testcontainers) | Модули с Testcontainers — прогонять раздельно (order, потом inventory) — daemon стабильнее |

## M5d — уроки (24.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 24.12.2026 | `docker compose up -d order-service` после code-изменений (M5c-3a) — образ не пересобран (Dec 22) → correlationId в логах нет → O2 1/3. Обнаружено фактом: `docker image inspect --format '{{.Created}}'` раньше commit'а | `up -d` **не пересобирает** образ — берёт старый. После изменений в коде main: `docker compose build <svc>` + `up -d`. Проверка: `docker image inspect <img> --format '{{.Created}}'` vs `git log -1 --format=%ci` |
| 24.12.2026 | `kafka_consumer_fetch_manager_records_lag_max` = NaN (все 4 топика) → O5 под вопросом. При этом `records_lag` = 0 (работает), `records_consumed_total` > 0 (consumer жив) | `_lag_max`/`_lag_avg` — rolling-window (заполняется только при non-empty fetch, NaN при idle). `records_lag` — прямой gauge, работает всегда. Для O5 использовать `records_lag`; `_max` — peak, опционален |
| 24.12.2026 | `application.properties` order: `product-service.url=${PRODUCT_SERVICE_URL:http://localhost:8081}` — fallback `localhost`. В docker-compose order-service env не задан → 503 product_unavailable в первом E2E | Fallback `localhost` в `application.properties` не работает в контейнере (localhost = сам контейнер). Compose должен задавать все URL сервисов явно (`PRODUCT_SERVICE_URL`, `INVENTORY_SERVICE_URL`). Проверка: `docker compose exec <svc> printenv | Select-String URL` |
| 24.12.2026 | Логи — наблюдаемость, не контракт: unit-тест на `log.info` не пишем, мутация «убран log.info» не применима (поведение не меняет) | Осознанное отступление от «мутация — доказательство» (правило 4) для не-контрактного кода (логи). Доказательство = E2E Loki verify (4/4 сервиса). Фиксировать в decisions-log явно |

## E2E — уроки (26.12.2026)

| Дата | Ситуация | Урок |
|---|---|---|
| 26.12.2026 | PS 5.1: длинные многострочные here-string (40+ строк) рассыпаются при вставке — вывод разваливается по экрану. Несколько раз подряд (lib.sh, f1-happy.sh, gen_uuid) | Большие файлы создавать через VS Code (новый файл → вставить → сохранить). В PS 5.1 — только короткие команды (1-5 строк). Verify: `Get-Content -Encoding UTF8 -First/Last N` + `bytes/BOM/CR/lines` |
| 26.12.2026 | Git Bash на Windows: нет `/proc/sys/kernel/random/uuid` и `uuidgen` → fallback `f1-$(date +%s)` → `OrderController` `UUID.fromString("f1-...")` → IllegalArgumentException → 500 | Генерировать UUID кроссплатформенно: `/proc` → `uuidgen` → `openssl rand -hex 16` → `powershell [guid]::NewGuid()`. Не хардкодить не-UUID fallback. Функция `gen_uuid()` в `e2e/lib.sh` |