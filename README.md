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

## Pruebas

```bash
cd IasAltamarBack && ./gradlew test   # unitarias + integración con PostgreSQL real (requiere Docker)
```

Las pruebas de integración levantan PostgreSQL 16 con Testcontainers y reinician el esquema y los datos
del enunciado antes de cada prueba.

## API

Todas las llamadas requieren el encabezado `X-Cliente-Id` (sesión simulada). Las respuestas incluyen
`Cache-Control: no-store`. Errores: `{"codigo":"...","mensaje":"...","campos":[{"campo":"...","mensaje":"..."}]}`.

### `POST /v1/transferencias`

Encabezados: `X-Cliente-Id`, `Idempotency-Key` (UUID generado por el cliente, uno por intención).

```json
{"cuentaOrigen":"4570018821","cuentaDestino":"4570033307","monto":250000,"descripcion":"Arriendo diciembre"}
```

| Estado | Código | Cuándo |
|---|---|---|
| 201 | — | Transferencia aplicada. Cuerpo: `id, estado, cuentaOrigen, cuentaDestino (enmascarada si es de tercero), monto, creadaEn` |
| 200 | — | La misma clave ya se procesó con el mismo cuerpo: misma respuesta original |
| 400 | `DATOS_INVALIDOS` | Formato inválido; `campos` lista todos los campos con error |
| 401 | `NO_AUTENTICADO` | Falta `X-Cliente-Id` o es inválido |
| 403 | `CUENTA_NO_AUTORIZADA` | La cuenta de origen no es del cliente (o no existe) |
| 409 | `IDEMPOTENCIA_CONFLICTO` | La clave ya se usó con otro cuerpo |
| 422 | `MISMA_CUENTA`, `CUENTA_ORIGEN_NO_DISPONIBLE`, `CUENTA_DESTINO_NO_DISPONIBLE`, `SALDO_INSUFICIENTE`, `LIMITE_DIARIO_EXCEDIDO` | Regla de negocio violada; la transferencia queda `RECHAZADA` y no mueve saldos. Repetir la misma intención devuelve el mismo 422 |
| 503 | `SERVICIO_NO_DISPONIBLE` | Saturación temporal (pool o bloqueo); no se aplicó nada, se puede reintentar con la misma clave (`Retry-After`) |

Reglas de formato: cuentas de 10 dígitos; `monto` entero de 1.000 a 3.000.000; `descripcion` opcional,
máximo 60 caracteres, sin caracteres de control. Límite diario: COP 5.000.000 por cliente, sumando todas sus
cuentas, por día calendario de Colombia (UTC−5).

## Desarrollo local

```bash
docker compose up -d postgres              # solo la base de datos

cd IasAltamarBack && ./gradlew bootRun     # API en :8081
cd IasAltamarFront && npm ci && npm start  # web en :4201, redirige /v1 a la API
```
