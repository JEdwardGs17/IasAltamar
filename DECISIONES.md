# Registro de decisiones — DS-FS-20261203-ahxh
Inicio: 2026-12-04 21:37 (UTC−5) · Fin de la Parte 1: <pendiente> · Fin: <pendiente>

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | El código, los archivos y los objetos de base de datos van en inglés; el contrato de la API conserva los nombres en español del enunciado (`/v1/transferencias`, `cuentaOrigen`, `SALDO_INSUFICIENTE`, `X-Cliente-Id`...). La documentación va en español. | El contrato es fijo "al pie de la letra" y la convención del equipo es código en inglés. Los identificadores Java en inglés se mapean al contrato con `@JsonProperty`. | Solo cambia la capa de DTO y anotaciones; el dominio y la base de datos no se afectan. |
| S-02 | Los puertos locales son 5434 (PostgreSQL), 8081 (API) y 4201 (web). | 5432, 8080 y 4200 suelen estar ocupados en un equipo de desarrollo (en el mío lo estaban). | Se cambian los `ports` de `docker-compose.yml` y el destino del proxy; lo demás se configura por variables de entorno. |
| S-03 | Las transferencias históricas de 4.1 se cargan tal cual, sin revalidarlas. | En hora de Colombia (UTC−5), C-1001 aplicó 2,5M + 1,8M + 0,8M = 5,1M el 1 de diciembre (T-0003 es 2026-12-02T01:30Z = 1 de diciembre, 20:30 COT), por encima del límite de 5M. En UTC el mismo día suma 4,3M: el sistema anterior probablemente calculaba el día en UTC. El histórico es un hecho; la regla nueva aplica a las transferencias nuevas. | Si los datos deben ser consistentes, T-0003 se marcaría para revisión; la implementación de la regla no cambia. |
| S-04 | Los saldos de 4.1 son saldos actuales y no se recalculan desde el histórico. | La tabla los entrega como el estado de las cuentas. | Un proceso de conciliación recalcularía los saldos desde el histórico. |
| S-05 | Las transferencias semilla no tienen `Idempotency-Key`. | Se crearon antes del módulo nuevo. | Ninguno: el índice único ignora las claves nulas. |
| S-06 | Las 400.000 transferencias sintéticas son del cliente E-9001, rotan entre las demás cuentas activas, ~2 % son rechazadas, terminan antes del día colombiano actual y no modifican saldos. | Modelan histórico para medir rendimiento; tocar saldos o el límite de hoy distorsionaría las pruebas funcionales. | Se ajusta `generate-volume.sql`; la API no se afecta. |

## Decisiones

### D-01 Java 17, Spring Boot 3.5 y Gradle wrapper
- **Tema:** stack
- **Contexto:** El enunciado exige Java 17+, Spring Boot 3 y Spring WebFlux. Spring Initializr ya no ofrece Boot 3.x (solo 4.x) y Gradle no está instalado en el equipo.
- **Alternativas consideradas:** (a) Boot 4.x desde Initializr: actual, pero incumple "Spring Boot 3". (b) Maven: igual de válido, pero el proyecto de referencia del equipo (IASBank) usa Gradle. (c) Gradle con Kotlin DSL: tipado, pero distinto al proyecto de referencia.
- **Decisión:** Spring Boot 3.5.16 (última 3.x), bytecode Java 17, Gradle 8.14.8 mediante wrapper, Groovy DSL.
- **Por qué:** Cumple literalmente el stack y cualquiera compila con `./gradlew` sin instalar Gradle.
- **Consecuencias y trade-offs:** Boot 3.5 está en su última línea de soporte; migrar a Boot 4 queda como trabajo futuro.
- **Dónde se ve:** `IasAltamarBack/build.gradle`, `IasAltamarBack/gradle/wrapper/gradle-wrapper.properties`.

### D-02 Arquitectura hexagonal (ports and adapters)
- **Tema:** arquitectura
- **Contexto:** El corte lo revisarán arquitectura y seguridad, y lo extenderá un desarrollador junior.
- **Alternativas consideradas:** (a) Capas controller/service/repository: menos código, pero las reglas de negocio terminan mezcladas con Spring y SQL. (b) Hexagonal: más interfaces, pero el núcleo es Java plano y se prueba sin base de datos.
- **Decisión:** Hexagonal, con la misma estructura del proyecto de referencia del equipo: `core/domain`, `core/ports/input|output`, `core/usecase`, `adapters/entrypoint|repository`, `config`.
- **Por qué:** Reglas como el límite diario, el enmascarado y la idempotencia viven en el núcleo y se prueban unitariamente sin Spring; los adapters (base de datos, HTTP) pueden cambiar sin tocarlas.
- **Consecuencias y trade-offs:** Más archivos por funcionalidad; se mitiga con un puerto por responsabilidad y sin abstracciones especulativas.
- **Dónde se ve:** `IasAltamarBack/src/main/java/com/iasaltamar`.

### D-03 PostgreSQL con R2DBC
- **Tema:** datos
- **Contexto:** El servidor es reactivo; las transferencias concurrentes nunca pueden violar saldo ni límite diario; la consulta del histórico debe escalar a 400.000 filas por cuenta.
- **Alternativas consideradas:** (a) H2 en modo R2DBC: sin instalación, pero con bloqueos y dialecto SQL distintos, así que las pruebas de concurrencia no demostrarían el comportamiento de producción. (b) MySQL: válido, pero sin índices parciales ni columnas `INCLUDE`. (c) PostgreSQL: bloqueo de filas con `FOR UPDATE`, `TIMESTAMPTZ`, índices parciales y covering; es el motor que muestran los registros del incidente (pool r2dbc, index scan).
- **Decisión:** PostgreSQL 16 con R2DBC (`r2dbc-postgresql` + `r2dbc-pool`).
- **Por qué:** Las garantías a demostrar (bloqueos, paginación keyset sobre 400k filas) dependen del motor real.
- **Consecuencias y trade-offs:** Requiere Docker para ejecutar localmente y en pruebas (Testcontainers).
- **Dónde se ve:** `docker-compose.yml`, `IasAltamarBack/src/main/resources/application.yml`.

### D-04 Flyway para esquema y datos semilla
- **Tema:** datos
- **Contexto:** Los datos de 4.1 deben cargarse al iniciar y el esquema debe evolucionar de forma segura.
- **Alternativas consideradas:** (a) `schema.sql` con `ConnectionFactoryInitializer` (proyecto de referencia): simple, pero sin versionar. (b) Flyway: versionado y repetible; necesita un driver JDBC que solo se usa al iniciar.
- **Decisión:** Migraciones Flyway `V1__create_schema.sql` y `V2__seed_data.sql`.
- **Por qué:** Las migraciones versionadas son lo que usa producción; la semilla se ejecuta exactamente una vez por base de datos.
- **Consecuencias y trade-offs:** Agrega el driver JDBC y `spring-jdbc` solo para migrar; la aplicación sigue siendo totalmente reactiva.
- **Dónde se ve:** `IasAltamarBack/src/main/resources/db/migration`.

### D-05 Docker Compose para todo el corte
- **Tema:** operación
- **Contexto:** La base de datos (e idealmente todo el corte) debe levantarse localmente con un solo comando.
- **Alternativas consideradas:** (a) Compose solo con la base: más liviano, pero el revisor debe iniciar API y web a mano. (b) Compose con base, API y web: un comando para todo.
- **Decisión:** `docker compose up --build -d` levanta PostgreSQL, la API (build multi-stage con Gradle, imagen JRE sin root) y la web (build de Angular servido por nginx).
- **Por qué:** El revisor obtiene el corte completo con un comando; el desarrollo local sigue funcionando con `./gradlew bootRun` y `npm start`.
- **Consecuencias y trade-offs:** El primer build descarga Gradle y las dependencias npm (unos minutos).
- **Dónde se ve:** `docker-compose.yml`, `IasAltamarBack/Dockerfile`, `IasAltamarFront/Dockerfile`.

### D-06 Angular 21 standalone, zoneless, Vitest
- **Tema:** stack
- **Contexto:** Se exige Angular 17+ para una sola pantalla.
- **Alternativas consideradas:** (a) NgModules y Karma: valores por defecto antiguos. (b) Componentes standalone, detección de cambios zoneless y Vitest: valores por defecto actuales del CLI.
- **Decisión:** Angular 21 con componentes standalone, zoneless, SCSS, sin SSR y sin router.
- **Por qué:** Una pantalla no necesita router ni SSR; los valores por defecto actuales implican menos configuración que explicar y mantener.
- **Consecuencias y trade-offs:** La detección de cambios con signals exige cuidado con el estado asíncrono.
- **Dónde se ve:** `IasAltamarFront`.

### D-07 Mismo origen para web y API en lugar de CORS
- **Tema:** seguridad
- **Contexto:** El navegador llama a la API.
- **Alternativas consideradas:** (a) Habilitar CORS en la API para el origen web. (b) Servir ambos bajo el mismo origen: proxy de desarrollo de Angular localmente y reverse proxy nginx en el contenedor.
- **Decisión:** Mismo origen; la API no tiene configuración CORS.
- **Por qué:** Menos superficie de ataque y sin solicitudes preflight en cada POST.
- **Consecuencias y trade-offs:** Otra topología de despliegue (dominios separados) necesitaría CORS explícito.
- **Dónde se ve:** `IasAltamarFront/proxy.conf.json`, `IasAltamarFront/nginx.conf`.

### D-08 Dos entidades: records de dominio inmutables separados de las entidades de persistencia
- **Tema:** diseño
- **Contexto:** El enunciado pide exactamente dos entidades, Cuenta y Transferencia, y el núcleo no debe depender de Spring.
- **Alternativas consideradas:** (a) Una clase anotada por entidad usada en todas partes: menos código, pero el dominio depende de Spring Data. (b) Records de dominio (`Account`, `Transfer`) más records de persistencia (`AccountEntity`, `TransferEntity`) con mapeo explícito.
- **Decisión:** (b). Los records de dominio son inmutables: `Account.debit` y `Account.credit` devuelven una cuenta nueva.
- **Por qué:** La inmutabilidad evita cambios aplicados a medias en un flujo reactivo, y el núcleo se prueba sin base de datos.
- **Consecuencias y trade-offs:** Un mapeo pequeño por entidad (`toDomain` / `fromDomain`).
- **Dónde se ve:** `core/domain/model`, `adapters/repository/account|transfer`.

### D-09 Dinero en pesos enteros: BIGINT / long
- **Tema:** datos
- **Contexto:** El contrato define `monto` como un entero en pesos, de 1.000 a 3.000.000.
- **Alternativas consideradas:** (a) `NUMERIC` / `BigDecimal`: admite centavos, pero agrega manejo de escala que el contrato no necesita. (b) `BIGINT` / `long`: enteros exactos, aritmética barata, sin redondeo.
- **Decisión:** (b); `Math.addExact` en los créditos para que un desbordamiento falle en lugar de dar la vuelta.
- **Por qué:** El dominio no tiene centavos; los enteros eliminan una clase de errores de redondeo.
- **Consecuencias y trade-offs:** Admitir centavos en el futuro requiere migrar las columnas de dinero.
- **Dónde se ve:** `V1__create_schema.sql`, `Account`, `Transfer`.

### D-10 Ids de transferencia generados por la base de datos, sin truncar
- **Tema:** datos
- **Contexto:** Los ids siguen el formato de negocio `T-0007`. Con 400.000 filas sintéticas los números superan cuatro dígitos; `lpad(n, 4)` trunca `400006` a `4000`, lo que generaría colisiones.
- **Alternativas consideradas:** (a) UUIDs: únicos, pero rompen el formato del contrato. (b) Generarlos en Java: requiere un viaje extra a la base por la secuencia. (c) Secuencia en la base más `next_transfer_id()` como valor por defecto de la columna.
- **Decisión:** (c): `'T-' || lpad(n, greatest(4, length(n)), '0')`.
- **Por qué:** Atómico, con el formato del contrato y nunca trunca.
- **Consecuencias y trade-offs:** Más allá de cuatro dígitos los ids no ordenan como texto; el orden siempre usa `created_at` y el id solo desempata.
- **Dónde se ve:** `V1__create_schema.sql`.

### D-11 Las transferencias rechazadas se guardan con su motivo
- **Tema:** diseño
- **Contexto:** La semilla contiene una transferencia rechazada (T-0004). Una solicitud repetida debe recibir el resultado original, incluido un rechazo.
- **Alternativas consideradas:** (a) No guardar rechazos: menos datos, pero un reintento de una intención rechazada se evaluaría de nuevo y podría aplicarse después. (b) Guardarlos como `REJECTED` con el motivo, sin mover dinero.
- **Decisión:** (b).
- **Por qué:** Deja traza de auditoría de lo que intentó el cliente y permite repetir un 422 de forma idempotente sin un almacenamiento aparte.
- **Consecuencias y trade-offs:** El histórico también muestra los intentos rechazados (la pantalla los etiqueta).
- **Dónde se ve:** `Transfer.rejected`, `transfers.rejection_reason`.

### D-12 La clave de idempotencia se guarda en la transferencia, única por cliente
- **Tema:** patrón
- **Contexto:** A 37 clientes se les aplicó una transferencia dos veces tras un corte de red; el cliente reintenta con la misma `Idempotency-Key`.
- **Alternativas consideradas:** (a) Tabla de idempotencia aparte que guarda la respuesta HTTP: genérica, pero es una tabla más y dos escrituras por transferencia. (b) Caché (Redis) con TTL de 24 h: rápida, pero no es transaccional con el movimiento de dinero. (c) Columnas `idempotency_key` y `request_hash` en `transfers`, con índice único `(client_id, idempotency_key)`.
- **Decisión:** (c), escrita en la misma transacción que los saldos.
- **Por qué:** La clave y el movimiento de dinero se confirman o revierten juntos, así que no puede existir un duplicado aunque falle el código de la aplicación; es el diseño más simple que lo garantiza.
- **Consecuencias y trade-offs:** Las claves se conservan tanto como la transferencia (más de las 24 h exigidas); reutilizar una clave después de 24 h sigue devolviendo el resultado original o un conflicto, en lugar de crear una transferencia nueva.
- **Dónde se ve:** `V1__create_schema.sql` (`ux_transfers_client_idempotency`), `Transfer.requestHash`.

### D-13 Valores de enums en inglés en la base; códigos del contrato solo en el borde HTTP
- **Tema:** diseño
- **Contexto:** El contrato usa valores en español (`APLICADA`, `SALDO_INSUFICIENTE`).
- **Alternativas consideradas:** (a) Guardar los valores del contrato: sin mapeo, pero acopla el almacenamiento al idioma de la API. (b) Guardar los valores del dominio (`APPLIED`, `INSUFFICIENT_BALANCE`) y mapear en el adapter HTTP.
- **Decisión:** (b), con restricciones `CHECK` en cada columna de enum.
- **Por qué:** El contrato de la API puede evolucionar (o versionarse) sin migrar datos.
- **Consecuencias y trade-offs:** Un mapeo explícito, verificado por el compilador con `switch` exhaustivo.
- **Dónde se ve:** `V1__create_schema.sql`, `ApiError`, `TransferDto`.

### D-14 Sin llave foránea en la cuenta de destino
- **Tema:** datos
- **Contexto:** Una transferencia rechazada puede tener como destino un número de cuenta que no existe.
- **Alternativas consideradas:** (a) Llave foránea, rechazando destinos desconocidos con 400/404: revela qué números existen. (b) Sin llave foránea; los destinos desconocidos se rechazan como `CUENTA_DESTINO_NO_DISPONIBLE`.
- **Decisión:** (b). La cuenta de origen conserva su llave foránea.
- **Por qué:** Evita la enumeración de cuentas y aun así registra el intento.
- **Consecuencias y trade-offs:** La integridad del destino la garantiza la aplicación para las transferencias aplicadas (exigen una cuenta existente y activa).
- **Dónde se ve:** `V1__create_schema.sql`.

### D-15 Índices diseñados para las dos consultas críticas
- **Tema:** rendimiento
- **Contexto:** El histórico de 8800004417 tiene 400.000 filas; la consulta del incidente leyó 383.114 filas en una sola solicitud.
- **Alternativas consideradas:** (a) Índice solo sobre `(source_account)`: igual ordena todas las filas de la cuenta. (b) `(source_account, created_at DESC, id DESC)` para páginas keyset, más un índice parcial covering `(client_id, created_at) INCLUDE (amount) WHERE status = 'APPLIED'` para el límite diario.
- **Decisión:** (b).
- **Por qué:** Medido con 400.000 filas: una página lee 21 filas en ~1 ms (`EXPLAIN ANALYZE`), sin importar el tamaño de la cuenta.
- **Consecuencias y trade-offs:** Inserciones algo más lentas; despreciable frente al beneficio en lectura.
- **Dónde se ve:** `V1__create_schema.sql`.

### D-16 Volumen sintético generado con una sola sentencia SQL
- **Tema:** rendimiento
- **Contexto:** Se necesitan 400.000 transferencias de 8800004417 en 13 meses para medir la API.
- **Alternativas consideradas:** (a) Llamar la API 400.000 veces: lento y limitado por el límite diario. (b) Un programa Java: más código que mantener. (c) `INSERT ... SELECT generate_series` en PostgreSQL.
- **Decisión:** (c), determinista (valores derivados del número de fila) y re-ejecutable (borra sus filas previas).
- **Por qué:** Carga 400.000 filas en ~10 s y produce los mismos datos en cualquier equipo, así las mediciones son comparables.
- **Consecuencias y trade-offs:** Se salta las reglas de negocio, lo cual es intencional para datos históricos.
- **Dónde se ve:** `IasAltamarBack/scripts/generate-volume.sql`, `generate-volume.sh`.

## Lo que dejé fuera y por qué

## Si tuviera más tiempo
