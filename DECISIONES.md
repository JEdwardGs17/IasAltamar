# Decision log — DS-FS-20261203-ahxh
Start: 2026-12-04 21:37 (UTC−5) · End of Part 1: <pending> · End: <pending>

## Assumptions
| # | Assumption | Why I assumed it | What would change if it is false |
|---|---|---|---|
| S-01 | Code, files, database objects and documents are written in English; the API contract keeps the Spanish names given by the assignment (`/v1/transferencias`, `cuentaOrigen`, `SALDO_INSUFICIENTE`, `X-Cliente-Id`...). | The contract is fixed "to the letter"; the team convention is English code. Java identifiers are English and mapped to the contract with `@JsonProperty`. | Only the DTO/annotation layer changes; domain and database are unaffected. |
| S-02 | Local ports are 5434 (PostgreSQL), 8081 (API) and 4201 (web). | 5432/8080/4200 are commonly taken on a developer machine (they were on mine). | Change the `ports` in `docker-compose.yml` and the proxy target; everything else is configurable by environment variables. |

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

## What I left out and why

## If I had more time
