# IasAltamar

Vertical slice of the **"Transferir a cuentas Altamar"** module of Banco Altamar: a reactive API
with its persistence (`IasAltamarBack`) and the single-page screen that consumes it (`IasAltamarFront`).

| Folder | Content |
|---|---|
| `IasAltamarBack` | Java 17 · Spring Boot 3.5 · WebFlux · R2DBC · PostgreSQL 16 · Flyway · Gradle |
| `IasAltamarFront` | Angular 21 · TypeScript · Vitest |
| `DECISIONES.md` | Decision log |

## Requirements

- Docker (with Docker Compose v2)
- To develop without containers: JDK 17+ and Node.js 20.19+ (Gradle is not needed: the wrapper downloads it)

## Run everything with one command

```bash
docker compose up --build -d
```

| Service | URL |
|---|---|
| Web | http://localhost:4201 |
| API | http://localhost:8081/v1/transferencias |
| PostgreSQL | `localhost:5434`, database/user/password `altamar` |

The schema and the initial data of the assignment are loaded by Flyway when the API starts.

Stop with `docker compose down` (add `-v` to delete the data).

## Synthetic volume (400,000 transfers)

For the performance measurement, load 400,000 transfers of account `8800004417` spread over 13 months
(the API must have started once, so the schema exists):

```bash
IasAltamarBack/scripts/generate-volume.sh   # about 10 s; re-runnable
```

## Local development

```bash
docker compose up -d postgres          # database only

cd IasAltamarBack && ./gradlew bootRun # API on :8081
cd IasAltamarFront && npm ci && npm start  # web on :4201, proxies /v1 to the API
```
