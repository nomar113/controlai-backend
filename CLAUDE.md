# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Controlaí is a payment notification and purchase invoice management backend built with **Kotlin 1.9.25**, **Spring Boot 3.5.7**, and **Gradle**. It uses MySQL 8.0, AWS SQS (via LocalStack for local dev), and Flyway for migrations. Java 21 is required.

## Common Commands

```bash
# Build
./gradlew build

# Run tests (only needs Docker running; no docker-compose services required)
./gradlew test

# Run tests with the class order reversed (detects order-dependent tests)
./gradlew test -PtestClassOrder=br.com.nomar.controlai.config.ReverseClassNameOrderer

# Run a single test class
./gradlew test --tests "br.com.nomar.controlai.SomeTestClass"

# Run application (start Docker services first)
docker-compose up -d
./gradlew bootRun
```

## Architecture

The project follows **Hexagonal Architecture (Ports & Adapters)** with two bounded contexts: `payments_notification` and `purchases_invoices`. There is also a cross-context read model (`Purchase`) that combines data from both contexts via a UNION query.

### Layer Structure

- **`domain/`** — Business logic: use cases (`@Component`), gateway interfaces (ports), entities, value objects. Use cases are the only domain classes with Spring annotations.
- **`application/`** — Adapters: REST controllers (`entrypoint/rest/`), SQS queue listener for payment notifications (`payments_notification/entrypoint/queue/`), JPA models and repositories (`entrypoint/database/`), Spring Data projections (`entrypoint/database/model/`), gateway implementations (`application/`, named `*Provider`), Response DTOs (`entrypoint/rest/response/`), parsers, converters.
- **`config/`** — Spring configuration beans (SQS client, CORS).

### Key Patterns

- **Gateway/Provider pattern**: `fun interface` defined in `domain/gateway/`, implementations in `application/application/` named as `*Provider`. Controllers never access repositories directly — always go through use cases and gateways.
- **Response DTO with factory method**: Response classes in `entrypoint/rest/response/` use a `companion object` with `from(entity)` to encapsulate domain → response mapping. Controllers use method references: `.map(SomeResponse::from)`.
- **Converter pattern**: `*Converter` classes in `application/converter/` handle bidirectional mapping between domain entities and JPA models (`toModel()`, `toEntity()`).
- **Projection pattern**: Interface projections (e.g., `PurchaseProjection`) in `entrypoint/database/model/` for native SQL queries that combine data from multiple tables. Used with dedicated repositories (e.g., `PurchaseRepository`) and mapped to domain read models (e.g., `Purchase`).
- **Async queue processing**: only payment notifications go through SQS (`payments-notifications`): `POST /payments/notification` enqueues the raw text and `PaymentNotificationQueueListener` polls the queue every 5 seconds, parses, and persists. Purchase invoices are written synchronously (`POST /purchases/invoices/pending`); the old `purchases-invoices` queue and `POST /purchases/invoice` were removed.
- **`Result<T>` monad**: Use cases and gateways return `Result` for error propagation instead of throwing exceptions.
- **Value Objects**: Domain values like `AccessKey` and `InvoiceUrl` enforce validation at construction via private constructor + `of()` factory method.

### API Endpoints

- `GET /health` — Health check
- `POST /payments/notification` — Enqueue payment notification text for parsing
- `GET /purchases` — List all purchases (UNION of `payment_notifications` and `purchase_invoices`)
- `POST /purchases/invoices/pending` — Register a scanned NFC-e QR Code as a `PENDING` invoice (sync; `201`, `400` invalid QR, `409` duplicate in the group)
- `GET /purchases/invoices` and `GET /purchases/invoices/{id}` — also return `isNew` (`processed_at > users.invoice_notice_seen_at` and no `invoice_views` row for the caller, so the "Nova" badge is per user) and `readFailureReason` (the `last_read_failure` code, only while `READ_FAILED`, else `null`)
- `GET /purchases/invoices/processed-notice` — `{ count }`: invoices of the caller's group `PROCESSED` after the caller's `invoice_notice_seen_at`; `POST /purchases/invoices/processed-notice/dismiss` sets `invoice_notice_seen_at = now` (`204`)
- `POST /purchases/invoices/{id}/view` — idempotent (`INSERT IGNORE` into `invoice_views`), `204`, `404` outside the group
- `POST /purchases/invoices/{id}/retry` — `READ_FAILED` → `PENDING` with `read_attempts = 0` and `last_read_failure = NULL` (conditional update); `200` with the invoice detail, `409` if the invoice is not `READ_FAILED`, `404` outside the group
- `GET /groups/members` — members of the caller's group, oldest first, with their resolved `sharePercentage` and `splitRuleIsDefault`; `PUT /groups/split-rule` `{ shares: [{ userId, percentage }] }` needs one share per member adding up to 100 with up to 2 decimals (`422` `INVALID_SPLIT_RULE` / `NOT_A_GROUP_MEMBER`)
- `PATCH /payments/notifications/{id}/responsible` and `PATCH /purchases/invoices/{id}/responsible` — `{ responsible: { type: SHARED | MEMBER, userId? } }`; changes the associated notification/NFC-e pair together. Both lists accept `responsible=SHARED|<userId>`
- `POST`/`PUT /payment-methods` — optional `defaultResponsible` and `payerUserId` (absent on `PUT` keeps the current value); responses add `resolvedPayerUserId`
- `GET /expense-split/summary?month=YYYY-MM` — settlement of the month (`404` without a budget, `400` invalid month). `GET /budgets?month=` returns `items[].actualByResponsible`
- `GET /internal/nfce-processor/invoices/pending?limit=50` — NFC-e processor queue: `PENDING`, not deleted invoices of all groups, fewest failed reads first, then oldest (`read_attempts ASC, created_at ASC`), so an invoice that keeps failing does not lead every run; returns `{ items: [{ id, invoiceUrl, accessKey, scannedAt }], remaining }`, never group or user data; `limit` 1–200, else `400`
- `POST /internal/nfce-processor/invoices/{id}/result` — data read from the SEFAZ (`InvoiceReadResultRequest`: header, `issuedAt` with offset, `change`, `items`, `payments`); returns `200 { outcome: PROCESSED | DISCARDED }`, `422 { message, reason }` when `InvoiceReadResult.of` rejects it (`INCOMPLETE_DATA` or `INCONSISTENT_DATA`, the processor then reports it to `failure`) or `400` for a malformed payload. Conditional on `PENDING` + same `accessKey` + not deleted (else `DISCARDED`, nothing changes)
- `POST /internal/nfce-processor/invoices/{id}/failure` — `{ accessKey, reason }` (an `InvoiceReadFailureReason`, else `400`) counts a failed read; returns `{ outcome: RETRY_SCHEDULED | READ_FAILED | DISCARDED, attempts }`. Conditional on `PENDING` + same `accessKey` + not deleted (else `DISCARDED`, nothing changes); at `nfce.processor.max-read-attempts` (default 3) the invoice becomes `READ_FAILED`

### NFC-e processor (`/internal/nfce-processor/**`)

The processor (`controlai-nfce-processor` repo) runs on demand on the operator's Mac, reads each `PENDING` invoice from the SEFAZ in a real Chrome and reports back through these endpoints. They are in `permitAll` (`SecurityConfig`) and in `PUBLIC_ROUTE_PATTERNS` (`PublicRoutes.kt`), so the subscription (402) and account deletion (423) guards skip them.

**Known risk — open without credential.** By the operator's decision the endpoints have no authentication, deviating from the PRD (`prd-processamento-nfce-pendentes`), which asks for a service credential. Anyone who finds the route can list the links and access keys of pending NFC-e (a SEFAZ link may lead to the consumer's CPF), write fake data into a known `PENDING` invoice or burn its attempts into `READ_FAILED`. Mitigations: isolated prefix, minimal responses, writes conditional on `PENDING` + `accessKey`, server-side revalidation of read results, and the user can retry or delete a failed invoice. **Recommendation:** require a simple `X-Service-Token` header (secret in the server env) before having paying users in volume; it does not change the rest of the design. Logs never include the invoice URL, access key, CNPJ or items. Metrics: counter `controlai.invoices.read{outcome}` and gauge `controlai.invoices.pending` (queue size at the last listing).

**`PENDING → PROCESSED`.** `InvoiceReadResult.of` revalidates the read result with a 0.02 tolerance: items not empty, total > 0, `issuedAt` present and a valid `Cnpj` (alphanumeric accepted), `items.size == totalItems` (else `INCOMPLETE_DATA`); Σ items ≈ subtotal, subtotal − discount ≈ total, Σ payments − change ≈ total with payments not empty (else `INCONSISTENT_DATA`). `ProcessInvoiceReadResultProvider` then runs in one `TransactionTemplate`: a conditional `UPDATE` (`markProcessed`) fills the header, sets `date = issuedAt` (UTC instant, so the purchase moves to the issue month), `processed_at = NOW(6)`, `read_attempts = 0` and `last_read_failure = NULL`, and only when it updated the row the items and payments are inserted; any exception rolls everything back. `invoice_url` and `access_key` are never changed and `change` is not stored. From then on the invoice behaves as any `PROCESSED` purchase.

### Expense split

`responsible_user_id` `NULL` means shared, so existing data needed no backfill. A card's `payer_user_id` `NULL` and any rounding leftover fall to the oldest member (`ORDER BY group_members.joined_at, id`), and a group without `group_split_shares` rows splits in equal parts. `SplitCalculator` is pure and works in cents. `FindMonthSplitExpensesProvider` must read the same rows as the budget's `totalActual` (`GetBudgetSummaryProvider`): change both together. New purchases take the card's default responsible in `SavePaymentNotificationProvider`; changing the default or the card never touches existing purchases. Accepting an invite resets the rule; leaving the group or deleting the account clears every reference to the user (`ReleaseMemberReferencesProvider`), so a new foreign key to `users` has to be added there.

### Subscription access

`billing.subscription-required` (`SUBSCRIPTION_REQUIRED`, default `false`) decides whether `SubscriptionGuardFilter` runs. By default access is open: every authenticated group is treated as paying. With `true`, a group without an active subscription gets `402`. The Kiwify webhook and the `subscriptions` table keep working in both modes. Tests of the `402` set the property to `true`.

### Data Flows

Write (async, payment notifications only): `REST Controller → Use Case → SQS Queue → Scheduled Listener → Parser → Use Case → Provider → JPA Repository → MySQL`

Write (sync): `REST Controller → Use Case → Provider → JPA Repository → MySQL`

Read (sync): `REST Controller → Use Case → Provider → JPA Repository → Domain Entity → Response DTO`

Read with projection (sync): `REST Controller → Use Case → Provider → JPA Repository (native UNION query) → Projection interface → Domain Read Model → Response DTO`

## Local Development

Docker Compose provides MySQL 8.0 (port 3306) and LocalStack 3.8.1 (port 4566, SQS emulation). The SQS queue `payments-notifications` is auto-created by `docker/localstack-init/01-create-sqs.sh`.

Environment variables have sensible defaults for local development in `application.yml`. Key ones: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `AWS_SQS_ENDPOINT`, `AWS_ACCOUNT_ID`.

## Database

Flyway migrations live in `src/main/resources/db/migration/`. Tables: `payment_notifications`, `purchase_invoices`, `purchase_payments`, `purchase_items`, `invoice_views`. A `purchase_invoices` row is `PENDING` (scanned link only), `PROCESSED` (a purchase) or `READ_FAILED` (the NFC-e processor gave up reading it); only `PROCESSED` invoices can be cancelled, associated or suggested.

## Testing

Tests use **JUnit 5** + **Kotlin Test** + **Mockito**. For unit tests, gateways are mocked via lambda `fun interface` syntax (`ListPurchasesGateway { Result.success(data) }`). Mockito is used only for infrastructure components (e.g., `SqsClient`).

Integration tests run against a disposable MySQL 8.0 started by **Testcontainers** (JDBC URL `jdbc:tc:mysql:8.0:///controlai`), created on each `./gradlew test` run with only the Flyway migrations applied. They only need Docker running: they do **not** use the docker-compose MySQL, and never touch the local `controlai` database. The datasource is set by `TestcontainersDatasourcePostProcessor` (test-only `EnvironmentPostProcessor`, registered in `src/test/resources/META-INF/spring.factories`) as the highest-precedence property source, because `./application.yml` and a `DB_URL` env var outrank `src/test/resources/application.properties`. It applies to any runner (Gradle or IDE).

- **Cleanup:** wipe business data with `TestDatabaseCleaner.deleteFinancialData()` (deletes in FK order). Never write an unscoped `DELETE FROM <table>` in a test class; a test may only delete its own rows directly (filtered by `group_id`, e-mail, id...).
- **No ambient data:** create the rows a test needs in its own setup; don't rely on rows left by migrations or by other test classes (the suite must pass in any class order).
- **Migration tests:** filter `information_schema` queries by `table_schema = DATABASE()`.

## Language

The codebase and git history use **Brazilian Portuguese** for domain terms, commit messages, and variable names related to business concepts. Follow this convention.
