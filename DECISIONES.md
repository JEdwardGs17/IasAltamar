# Decision log — DS-FS-20261203-ahxh
Start: 2026-12-04 21:37 (UTC−5) · End of Part 1: <pending> · End: <pending>

## Assumptions
| # | Assumption | Why I assumed it | What would change if it is false |
|---|---|---|---|
| S-01 | Code, files, database objects and documents are written in English; the API contract keeps the Spanish names given by the assignment (`/v1/transferencias`, `cuentaOrigen`, `SALDO_INSUFICIENTE`, `X-Cliente-Id`...). | The contract is fixed "to the letter"; the team convention is English code. Java identifiers are English and mapped to the contract with `@JsonProperty`. | Only the DTO/annotation layer changes; domain and database are unaffected. |
| S-02 | Local ports are 5434 (PostgreSQL), 8081 (API) and 4201 (web). | 5432/8080/4200 are commonly taken on a developer machine (they were on mine). | Change the `ports` in `docker-compose.yml` and the proxy target; everything else is configurable by environment variables. |
| S-03 | The historical transfers of 4.1 are loaded as given, without re-validating them. | In Colombian time (UTC−5), C-1001 applied 2.5M + 1.8M + 0.8M = 5.1M on December 1 (T-0003 is 2026-12-02T01:30Z = Dec 1, 20:30 COT), above the 5M limit. In UTC the same day sums 4.3M: the legacy system most likely computed the day in UTC. History is a fact; the new rule applies to new transfers. | If the data must be consistent, T-0003 would be flagged for review; the rule implementation does not change. |
| S-04 | The balances of 4.1 are current balances, not to be recomputed from the transfer history. | The table gives them as the state of the accounts. | A reconciliation job would recompute balances from history. |
| S-05 | Seed transfers have no Idempotency-Key. | They were created before the new module. | None: the unique index ignores null keys. |
| S-06 | The 400,000 synthetic transfers belong to client E-9001, rotate among the other active accounts, are ~2% rejected, end before the current Colombian day and do not modify balances. | They model history for the performance measurement; touching balances or today's limit would distort functional tests. | Adjust `generate-volume.sql`; the API is unaffected. |

## Decisions

### D-01 Java 17, Spring Boot 3.5 and Gradle wrapper
- **Topic:** stack
- **Context:** The assignment requires Java 17+, Spring Boot 3 and Spring WebFlux. Spring Initializr no longer offers Boot 3.x (only 4.x) and Gradle is not installed on the machine.
- **Alternatives considered:** (a) Boot 4.x from Initializr: current, but breaks the "Spring Boot 3" requirement. (b) Maven: equally valid, but the team reference project (IASBank) uses Gradle. (c) Gradle Kotlin DSL: type-safe, but differs from the reference project.
- **Decision:** Spring Boot 3.5.16 (latest 3.x), Java 17 bytecode, Gradle 8.14.8 through the wrapper, Groovy DSL.
- **Why:** Complies literally with the stack requirement and lets anyone build with `./gradlew` without installing Gradle.
- **Consequences and trade-offs:** Boot 3.5 is in its last support line; migrating to Boot 4 is future work.
- **Where:** `IasAltamarBack/build.gradle`, `IasAltamarBack/gradle/wrapper/gradle-wrapper.properties`.

### D-02 Hexagonal architecture (ports and adapters)
- **Topic:** architecture
- **Context:** The slice must be reviewed by architecture and security and extended by a junior developer.
- **Alternatives considered:** (a) Layered controller/service/repository: less code, but business rules end up mixed with Spring and SQL. (b) Hexagonal: more interfaces, but the core is plain Java and testable without a database.
- **Decision:** Hexagonal, with the same layout as the team reference project: `core/domain`, `core/ports/input|output`, `core/usecase`, `adapters/entrypoint|repository`, `config`.
- **Why:** Rules such as the daily limit, masking and idempotency live in the core and are unit-tested without Spring; adapters can change (database, HTTP) without touching them.
- **Consequences and trade-offs:** More files per feature; mitigated by keeping one port per responsibility and no speculative abstractions.
- **Where:** `IasAltamarBack/src/main/java/com/iasaltamar`.

### D-03 PostgreSQL with R2DBC
- **Topic:** data
- **Context:** The server is reactive; concurrent transfers must never break balance or daily limit; the history query must scale to 400,000 rows per account.
- **Alternatives considered:** (a) H2 in R2DBC mode: zero setup, but different locking and SQL dialect, so concurrency tests would not prove production behaviour. (b) MySQL: valid, but lacks partial indexes and `INCLUDE` columns. (c) PostgreSQL: row locks with `FOR UPDATE`, `TIMESTAMPTZ`, partial and covering indexes; it is the engine shown in the incident logs (r2dbc pool, index scan).
- **Decision:** PostgreSQL 16 accessed with R2DBC (`r2dbc-postgresql` + `r2dbc-pool`).
- **Why:** The guarantees to prove (locks, keyset pagination over 400k rows) depend on the real engine.
- **Consequences and trade-offs:** Needs Docker to run locally and in tests (Testcontainers).
- **Where:** `docker-compose.yml`, `IasAltamarBack/src/main/resources/application.yml`.

### D-04 Flyway for schema and seed data
- **Topic:** data
- **Context:** The data of section 4.1 must be loaded on startup; the schema must evolve safely.
- **Alternatives considered:** (a) `schema.sql` with `ConnectionFactoryInitializer` (reference project): simple, but not versioned. (b) Flyway: versioned and repeatable; needs a JDBC driver used only at startup.
- **Decision:** Flyway migrations `V1__create_schema.sql` and `V2__seed_data.sql`.
- **Why:** Versioned migrations are what production uses; the seed runs exactly once per database.
- **Consequences and trade-offs:** Adds the JDBC driver and `spring-jdbc` to the classpath only for migrations; the application itself stays fully reactive.
- **Where:** `IasAltamarBack/src/main/resources/db/migration`.

### D-05 Docker Compose for the whole slice
- **Topic:** operation
- **Context:** The database (and ideally the whole slice) must start locally with one command.
- **Alternatives considered:** (a) Compose with only the database: lighter, but the reviewer must start API and web by hand. (b) Compose with database, API and web: one command for everything.
- **Decision:** `docker compose up --build -d` starts PostgreSQL, the API (multi-stage Gradle build, non-root JRE image) and the web (Angular build served by nginx).
- **Why:** The reviewer gets the full slice with one command; local development still works with `./gradlew bootRun` and `npm start`.
- **Consequences and trade-offs:** The first build downloads Gradle and npm dependencies (a few minutes).
- **Where:** `docker-compose.yml`, `IasAltamarBack/Dockerfile`, `IasAltamarFront/Dockerfile`.

### D-06 Angular 21 standalone, zoneless, Vitest
- **Topic:** stack
- **Context:** Angular 17+ is required for a single screen.
- **Alternatives considered:** (a) NgModules and Karma: older defaults. (b) Standalone components, zoneless change detection and Vitest: current CLI defaults.
- **Decision:** Angular 21 with standalone components, zoneless, SCSS, no SSR and no router.
- **Why:** One screen needs neither router nor SSR; current defaults mean less configuration to explain and maintain.
- **Consequences and trade-offs:** Signals-based change detection requires care with asynchronous state.
- **Where:** `IasAltamarFront`.

### D-07 Same origin for web and API instead of CORS
- **Topic:** security
- **Context:** The browser calls the API.
- **Alternatives considered:** (a) Enable CORS on the API for the web origin. (b) Serve both under the same origin: Angular dev proxy locally, nginx reverse proxy in the container.
- **Decision:** Same origin; the API has no CORS configuration.
- **Why:** Less attack surface and no preflight requests on every POST.
- **Consequences and trade-offs:** A different deployment topology (separate domains) would need explicit CORS.
- **Where:** `IasAltamarFront/proxy.conf.json`, `IasAltamarFront/nginx.conf`.

### D-08 Two entities, immutable domain records separate from persistence entities
- **Topic:** design
- **Context:** The assignment asks for exactly two entities, Account and Transfer, and the core must not depend on Spring.
- **Alternatives considered:** (a) One annotated class per entity used everywhere: less code, but the domain depends on Spring Data. (b) Domain records (`Account`, `Transfer`) plus persistence records (`AccountEntity`, `TransferEntity`) with explicit mapping.
- **Decision:** (b). Domain records are immutable: `Account.debit` and `Account.credit` return a new account.
- **Why:** Immutability prevents half-applied changes in a reactive flow, and the core is tested without a database.
- **Consequences and trade-offs:** A small mapping per entity (`toDomain` / `fromDomain`).
- **Where:** `core/domain/model`, `adapters/repository/account|transfer`.

### D-09 Money as whole pesos in BIGINT / long
- **Topic:** data
- **Context:** The contract defines `monto` as an integer number of pesos, from 1,000 to 3,000,000.
- **Alternatives considered:** (a) `NUMERIC` / `BigDecimal`: supports cents, but adds scale handling the contract does not need. (b) `BIGINT` / `long`: exact integers, cheap arithmetic, no rounding.
- **Decision:** (b); `Math.addExact` on credits so an overflow fails instead of wrapping.
- **Why:** The domain has no cents; integers remove a class of rounding bugs.
- **Consequences and trade-offs:** Supporting cents later needs a migration of the money columns.
- **Where:** `V1__create_schema.sql`, `Account`, `Transfer`.

### D-10 Transfer ids generated by the database, without truncation
- **Topic:** data
- **Context:** Ids follow the business format `T-0007`. With 400,000 synthetic rows, numbers exceed four digits; `lpad(n, 4)` truncates `400006` to `4000`, which would collide.
- **Alternatives considered:** (a) UUIDs: unique, but break the contract format. (b) Generated in Java: needs an extra round trip for the sequence. (c) Database sequence plus `next_transfer_id()` as the column default.
- **Decision:** (c): `'T-' || lpad(n, greatest(4, length(n)), '0')`.
- **Why:** Atomic, contract format, never truncates.
- **Consequences and trade-offs:** Ids are not sortable as text beyond four digits; ordering always uses `created_at`, with the id only as a tie-breaker.
- **Where:** `V1__create_schema.sql`.

### D-11 Rejected transfers are stored with their reason
- **Topic:** design
- **Context:** The seed contains a rejected transfer (T-0004). A repeated request must get the original outcome, including a rejection.
- **Alternatives considered:** (a) Do not store rejections: less data, but a retry of a rejected intention would be evaluated again and could be applied later. (b) Store them as `REJECTED` with the reason, never moving money.
- **Decision:** (b).
- **Why:** Audit trail of what the customer attempted, and the idempotent replay of a 422 without a separate store.
- **Consequences and trade-offs:** The history shows rejected attempts too (the screen labels them).
- **Where:** `Transfer.rejected`, `transfers.rejection_reason`.

### D-12 Idempotency key stored on the transfer, unique per client
- **Topic:** pattern
- **Context:** 37 customers had a transfer applied twice after a network cut; the client retries with the same `Idempotency-Key`.
- **Alternatives considered:** (a) Separate idempotency table storing the HTTP response: generic, but one more table and two writes per transfer. (b) Cache (Redis) with a 24 h TTL: fast, but not transactional with the money movement. (c) `idempotency_key` and `request_hash` columns on `transfers`, with a unique index on `(client_id, idempotency_key)`.
- **Decision:** (c), written in the same transaction as the balances.
- **Why:** The key and the money movement commit or roll back together, so a duplicate cannot exist even if application code fails; it is the simplest design that guarantees it.
- **Consequences and trade-offs:** Keys are kept as long as the transfer (more than the 24 h required); reusing a key after 24 h still returns the original outcome or a conflict instead of creating a new transfer.
- **Where:** `V1__create_schema.sql` (`ux_transfers_client_idempotency`), `Transfer.requestHash`.

### D-13 English enum values in the database, contract codes only at the HTTP edge
- **Topic:** design
- **Context:** The contract uses Spanish values (`APLICADA`, `SALDO_INSUFICIENTE`).
- **Alternatives considered:** (a) Store the contract values: no mapping, but couples storage to the API language. (b) Store domain values (`APPLIED`, `INSUFFICIENT_BALANCE`) and map at the HTTP adapter.
- **Decision:** (b), with `CHECK` constraints on every enum column.
- **Why:** The API contract can evolve (or be versioned) without migrating data.
- **Consequences and trade-offs:** One explicit mapping, checked by the compiler through exhaustive `switch`.
- **Where:** `V1__create_schema.sql`, `ApiError`, `TransferDto`.

### D-14 No foreign key on the destination account
- **Topic:** data
- **Context:** A rejected transfer may target an account number that does not exist.
- **Alternatives considered:** (a) Foreign key, rejecting unknown destinations with a 400/404: reveals which numbers exist. (b) No foreign key; unknown destinations are rejected as `CUENTA_DESTINO_NO_DISPONIBLE`.
- **Decision:** (b). The source account keeps its foreign key.
- **Why:** Avoids account enumeration and still records the attempt.
- **Consequences and trade-offs:** Integrity of the destination is enforced by the application for applied transfers (they require an existing, active account).
- **Where:** `V1__create_schema.sql`.

### D-15 Indexes designed for the two hot queries
- **Topic:** performance
- **Context:** The history of 8800004417 has 400,000 rows; the incident query read 383,114 rows for one request.
- **Alternatives considered:** (a) Index on `(source_account)` only: still sorts every row of the account. (b) `(source_account, created_at DESC, id DESC)` for keyset pages, plus a partial covering index `(client_id, created_at) INCLUDE (amount) WHERE status = 'APPLIED'` for the daily limit.
- **Decision:** (b).
- **Why:** Measured with 400,000 rows: a page reads 21 rows in about 1 ms (`EXPLAIN ANALYZE`), independently of the account size.
- **Consequences and trade-offs:** Slightly slower inserts; negligible next to the read benefit.
- **Where:** `V1__create_schema.sql`.

### D-16 Synthetic volume generated with one SQL statement
- **Topic:** performance
- **Context:** 400,000 transfers of 8800004417 over 13 months are needed to measure the API.
- **Alternatives considered:** (a) Calling the API 400,000 times: slow and bounded by the daily limit. (b) A Java program: more code to maintain. (c) `INSERT ... SELECT generate_series` in PostgreSQL.
- **Decision:** (c), deterministic (values derived from the row number) and re-runnable (deletes its previous rows).
- **Why:** Loads 400,000 rows in about 10 s and gives the same data on every machine, so measurements are comparable.
- **Consequences and trade-offs:** Bypasses business rules, which is intended for historical data.
- **Where:** `IasAltamarBack/scripts/generate-volume.sql`, `generate-volume.sh`.

## What I left out and why

## If I had more time
