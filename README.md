# IasAltamar

Corte vertical del módulo **«Transferir a cuentas Altamar»** de Banco Altamar: una API reactiva con su
persistencia (`IasAltamarBack`) y la pantalla de una sola página que la consume (`IasAltamarFront`).

| Carpeta | Contenido |
|---|---|
| `IasAltamarBack` | Java 17 · Spring Boot 3.5 · WebFlux · R2DBC · PostgreSQL 16 · Flyway · Gradle |
| `IasAltamarFront` | Angular 21 · TypeScript · Vitest |
| `DECISIONES.md` | Registro de decisiones |

## Requisitos

- Docker (con Docker Compose v2)
- Para desarrollar sin contenedores: JDK 17+ y Node.js 20.19+ (no hace falta instalar Gradle: el wrapper lo descarga)

## Levantar todo con un solo comando

```bash
docker compose up --build -d
```

| Servicio | URL |
|---|---|
| Web | http://localhost:4201 |
| API | http://localhost:8081/v1/transferencias |
| PostgreSQL | `localhost:5434`, base/usuario/contraseña `altamar` |

Flyway carga el esquema y los datos iniciales del enunciado cuando arranca la API.

Para detener: `docker compose down` (agrega `-v` para borrar los datos).

## Volumen sintético (400.000 transferencias)

Para la medición de rendimiento, carga 400.000 transferencias de la cuenta `8800004417` repartidas en 13 meses
(la API debe haber arrancado al menos una vez para que exista el esquema):

```bash
IasAltamarBack/scripts/generate-volume.sh   # ~10 s; se puede re-ejecutar
```

## Desarrollo local

```bash
docker compose up -d postgres              # solo la base de datos

cd IasAltamarBack && ./gradlew bootRun     # API en :8081
cd IasAltamarFront && npm ci && npm start  # web en :4201, redirige /v1 a la API
```
