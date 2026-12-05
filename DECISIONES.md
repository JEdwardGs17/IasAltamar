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
| S-07 | Una cuenta de origen propia pero BLOQUEADA responde 422 `CUENTA_ORIGEN_NO_DISPONIBLE`. | El enunciado exige que ambas cuentas estén disponibles, pero el contrato solo lista el código del destino. Reusar `CUENTA_DESTINO_NO_DISPONIBLE` confundiría al cliente y un 403 diría que la cuenta no es suya. | Se mapearía a otro código en `ApiError`; la regla no cambia. |
| S-08 | Sin `X-Cliente-Id` o con formato inválido (`[A-Z]-dígitos`) se responde 401 `NO_AUTENTICADO`. | El contrato no define este caso; sin cliente autenticado no se puede autorizar nada. | Con un proveedor de identidad real, el 401 lo emitiría el filtro de autenticación. |
| S-09 | `descripcion`: se rechaza si contiene caracteres de control Unicode (`\p{Cc}`, incluidos `\n` y `\t`), se recortan los espacios de los extremos y una descripción vacía equivale a no enviarla. El máximo de 60 se cuenta en unidades UTF-16, igual que `maxlength` del navegador. | Coherencia exacta de la validación entre cliente y servidor. | Se ajusta el validador de ambas capas. |
| S-10 | Repetir una intención que fue rechazada devuelve el mismo 422, no un 200. | El contrato dice "la misma respuesta original"; la respuesta original de un rechazo es el 422. | Se respondería 200 con el comprobante rechazado. |
| S-11 | Las transferencias entre cuentas propias cuentan para el límite diario. | El glosario suma "las transferencias aplicadas desde todas sus cuentas", sin excepción. | Se excluirían en la consulta de `sumAppliedAmount`. |
| S-12 | Los campos JSON desconocidos se ignoran y no forman parte de la huella de idempotencia. | Compatibilidad hacia adelante con clientes más nuevos. | Se activaría `FAIL_ON_UNKNOWN_PROPERTIES`. |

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

### D-17 Orden de evaluación de una transferencia
- **Tema:** diseño
- **Contexto:** Una solicitud puede fallar por varias causas a la vez; el código devuelto debe ser predecible.
- **Alternativas consideradas:** (a) Evaluar idempotencia primero: un reintento respondería aunque la cuenta ya no fuera del cliente. (b) Autenticación → formato → bloqueo → autorización → idempotencia → reglas.
- **Decisión:** (b): 401 → 400 → 403 → 200/409 (intención conocida) → 422 (primera regla violada) → 201.
- **Por qué:** Nada se evalúa sin cliente ni con datos mal formados; la idempotencia se consulta con las cuentas ya bloqueadas, así que un reintento concurrente espera al original y encuentra su clave.
- **Consecuencias y trade-offs:** Un 403 no se guarda ni consume la clave: un reintento vuelve a responder 403.
- **Dónde se ve:** `TransferController`, `TransferUseCaseImpl`.

### D-18 Validación de entrada explícita en el adapter HTTP y Jackson estricto
- **Tema:** diseño
- **Contexto:** El 400 debe listar todos los campos inválidos, incluido el encabezado `Idempotency-Key`, con los nombres JSON del contrato.
- **Alternativas consideradas:** (a) Bean Validation con `@Valid`: declarativo, pero valida el encabezado por separado (no se listan todos los errores juntos) y reporta los nombres Java (`sourceAccount`), no los del contrato. (b) Un `TransferInputValidator` explícito que valida encabezado y cuerpo juntos y produce el `TransferRequest` del dominio.
- **Decisión:** (b), más Jackson sin coerción de escalares ni decimales como enteros (`"monto": 2500.5` o `"monto": "2500"` son 400).
- **Por qué:** Un solo lugar con las reglas de formato, con los mismos mensajes que usará el cliente web; el dominio solo recibe solicitudes válidas.
- **Consecuencias y trade-offs:** Unas 40 líneas de validación a mano en lugar de anotaciones; se elimina la dependencia de `spring-boot-starter-validation`.
- **Dónde se ve:** `TransferInputValidator`, `application.yml` (`spring.jackson`).

### D-19 Reglas de negocio con Strategy y Composite ordenado
- **Tema:** patrón
- **Contexto:** Cinco reglas (misma cuenta, origen disponible, destino disponible, saldo, límite diario) cuyo orden decide el código de rechazo, y que crecerán (por ejemplo, horarios o listas restrictivas).
- **Alternativas consideradas:** (a) Una cadena de `if` en el caso de uso: rápida de escribir, pero cada regla nueva modifica el caso de uso. (b) Una interfaz `TransferRule` por regla (Strategy) y `TransferRules` que las evalúa en orden y devuelve la primera violación (Composite).
- **Decisión:** (b).
- **Por qué:** Responsabilidad única por regla, cada una con su prueba; agregar una regla no modifica el caso de uso (abierto/cerrado).
- **Consecuencias y trade-offs:** Cinco clases pequeñas; el orden vive en un único lugar (`TransferRules.standard()`).
- **Dónde se ve:** `core/domain/rule`.

### D-20 Un rechazo de negocio es un resultado, no una excepción
- **Tema:** diseño
- **Contexto:** Un 422 se guarda como transferencia `REJECTED` y su transacción debe confirmarse; un 403 o un 409 no deben guardar nada.
- **Alternativas consideradas:** (a) Excepciones para todo: la transacción se revertiría y el rechazo se perdería. (b) Las reglas devuelven `Optional<RejectionReason>`; solo los errores que deben revertir (403, 409) son excepciones.
- **Decisión:** (b).
- **Por qué:** El flujo distingue sin ambigüedad lo que se confirma (aplicada o rechazada) de lo que se revierte.
- **Consecuencias y trade-offs:** El controller traduce un resultado rechazado a 422 con `ApiError.from(reason)`.
- **Dónde se ve:** `TransferRule`, `BusinessException`, `TransferUseCaseImpl`, `TransferController`.

### D-21 Bloqueo pesimista de las cuentas del cliente y del destino
- **Tema:** rendimiento
- **Contexto:** Un mismo cliente puede transferir a la vez desde la app y el portal, incluso desde cuentas distintas; ni el saldo ni el límite diario (que suma todas sus cuentas) pueden violarse.
- **Alternativas consideradas:** (a) Bloqueo optimista con columna de versión: con contención obliga a reintentos y no cubre el límite diario entre cuentas distintas. (b) `UPDATE ... SET balance = balance - x WHERE balance >= x`: protege el saldo, no el límite diario. (c) Aislamiento `SERIALIZABLE`: correcto, pero exige reintentar fallos de serialización. (d) `pg_advisory_xact_lock` por cliente: efectivo, pero es una función propia de PostgreSQL fuera del modelo de datos. (e) `SELECT ... FOR UPDATE` de todas las cuentas del cliente más la de destino, ordenadas por número, en `READ COMMITTED`.
- **Decisión:** (e), con `lock_timeout` de 3 s.
- **Por qué:** Serializa justo lo que comparte estado (las cuentas del cliente y el destino) con SQL estándar; el orden fijo evita deadlocks entre transferencias cruzadas; probado con 16 solicitudes concurrentes desde las dos cuentas de C-1001: exactamente 5M aplicados.
- **Consecuencias y trade-offs:** Las transferencias de un mismo cliente se procesan una a la vez (aceptable para un cliente); un bloqueo que no se obtiene en 3 s responde 503 reintentable.
- **Dónde se ve:** `AccountRepository.lockForTransfer`, `TransactionAdapter`, `application.yml`.

### D-22 Idempotencia: consulta bajo bloqueo, huella del cuerpo y alcance por cliente
- **Tema:** patrón
- **Contexto:** Complementa D-12: cómo se decide entre aplicar, repetir (200) o rechazar por conflicto (409).
- **Alternativas consideradas:** (a) Consultar la clave antes del bloqueo: dos reintentos simultáneos la verían ausente y uno fallaría contra el índice único. (b) Consultarla después del bloqueo, comparando el SHA-256 del contenido de negocio.
- **Decisión:** (b). Misma clave y misma huella → resultado original (201 se repite como 200; un 422 se repite como 422). Misma clave y otra huella → 409. La clave es única por cliente.
- **Por qué:** El bloqueo hace que el reintento espere al original y encuentre la clave confirmada; el índice único sigue siendo la última garantía. Probado con 10 reintentos simultáneos: un 201, nueve 200, una sola transferencia.
- **Consecuencias y trade-offs:** La huella ignora campos desconocidos y normaliza la descripción (S-09, S-12).
- **Dónde se ve:** `TransferUseCaseImpl.findOriginalOutcome`, `TransferRequest.hash`.

### D-23 Enmascaramiento en el núcleo y en los registros
- **Tema:** seguridad
- **Contexto:** El número completo de una cuenta de tercero no puede salir del servidor ni quedar en registros.
- **Alternativas consideradas:** (a) Enmascarar en el controller o con un serializador Jackson: un endpoint nuevo podría olvidarlo. (b) Construir la salida solo mediante `TransferView.of(transfer, destinoPropio)`, que enmascara en el núcleo, y un conversor de Logback que enmascara cualquier secuencia de 10 dígitos.
- **Decisión:** (b). Las cuentas propias se muestran completas (el glosario solo enmascara las de terceros).
- **Por qué:** Defensa en profundidad: ningún adapter recibe el número de tercero sin enmascarar, y aunque un log incluya un número, sale enmascarado.
- **Consecuencias y trade-offs:** El conversor también enmascara otros números de 10 dígitos (por ejemplo, epoch en segundos); es aceptable en registros.
- **Dónde se ve:** `TransferView`, `AccountNumberMaskingConverter`, `logback-spring.xml`.

### D-24 Sin enumeración de cuentas
- **Tema:** seguridad
- **Contexto:** Las respuestas no deben permitir descubrir qué números de cuenta existen.
- **Alternativas consideradas:** (a) 404 para cuentas inexistentes: revela existencia. (b) Origen inexistente → 403 igual que una cuenta ajena; destino inexistente → 422 `CUENTA_DESTINO_NO_DISPONIBLE` igual que una bloqueada.
- **Decisión:** (b).
- **Por qué:** Las respuestas son indistinguibles entre "no existe" y "no disponible/no autorizada".
- **Consecuencias y trade-offs:** El cliente recibe un mensaje menos específico ante un error de digitación del destino.
- **Dónde se ve:** `TransferUseCaseImpl.authorizedSource`, `DestinationAccountAvailableRule`.

### D-25 Una excepción por capa y un catálogo único de errores
- **Tema:** diseño
- **Contexto:** Todos los errores deben seguir el formato `{"codigo","mensaje","campos"}`; el cliente reintenta ante 503. Una clase de excepción por cada error obliga a crear clase y handler nuevos por cada caso.
- **Alternativas consideradas:** (a) Una excepción por error (`UnauthorizedAccountException`, `InvalidRequestException`...): tipado fuerte, pero se multiplican clases y handlers. (b) Una excepción por capa tipada por un enum: `BusinessException(BusinessError)` en el núcleo y `ApiException(ApiError, campos)` en el borde HTTP; `ApiError` es el catálogo del contrato (código, estado HTTP, mensaje) y traduce los errores del núcleo con `switch` exhaustivos.
- **Decisión:** (b). Pool agotado, `lock_timeout` o `statement_timeout` → 503 `SERVICIO_NO_DISPONIBLE` con `Retry-After: 1`; cualquier otro error → 500 sin detalles internos (el detalle queda en el log enmascarado).
- **Por qué:** Un solo lugar define el contrato de errores; un error nuevo del núcleo no compila hasta tener su código HTTP. El núcleo no conoce HTTP y el adapter no conoce SQL.
- **Consecuencias y trade-offs:** `campos` siempre está presente (vacío cuando no aplica), para que el cliente no distinga casos.
- **Dónde se ve:** `core/domain/errors`, `adapters/entrypoint/http/error`.

### D-26 Cliente autenticado resuelto como argumento del controller
- **Tema:** seguridad
- **Contexto:** Todas las llamadas requieren `X-Cliente-Id` (sesión simulada) y la autorización sobre cuentas es obligatoria.
- **Alternativas consideradas:** (a) `@RequestHeader` en cada método: se repite la validación. (b) Un `WebFilter`: sus errores no pasan por el `@RestControllerAdvice` y habría que duplicar el formato de error. (c) Un `HandlerMethodArgumentResolver` de `AuthenticatedClient`.
- **Decisión:** (c).
- **Por qué:** Declarar el parámetro hace obligatoria la autenticación del endpoint, y el 401 usa el mismo formato de error.
- **Consecuencias y trade-offs:** Al integrar un proveedor real solo cambia el resolver (leería el token en lugar del encabezado).
- **Dónde se ve:** `AuthenticatedClientArgumentResolver`, `WebConfig`.

### D-27 Reloj inyectable y fechas en segundos UTC
- **Tema:** diseño
- **Contexto:** El límite diario depende del día colombiano y debe probarse en sus bordes; el contrato muestra `creadaEn` como `2026-12-03T15:04:05Z`.
- **Alternativas consideradas:** (a) `Instant.now()` directo: imposible probar la medianoche colombiana. (b) `java.time.Clock` inyectado en el caso de uso.
- **Decisión:** (b), con `creadaEn` truncado a segundos.
- **Por qué:** Las pruebas fijan el instante exacto (por ejemplo, 23:00 y 00:30 hora Colombia) y la respuesta coincide con el formato del contrato.
- **Consecuencias y trade-offs:** Dos transferencias en el mismo segundo se ordenan por id.
- **Dónde se ve:** `UseCaseConfig.clock`, `TransferUseCaseImpl`, `MutableClock`.

### D-28 Cabeceras de no almacenamiento
- **Tema:** seguridad
- **Contexto:** Ningún dato de transferencias debe quedar en el navegador ni en cachés intermedias.
- **Alternativas consideradas:** (a) Spring Security solo por sus cabeceras: una dependencia grande para dos cabeceras. (b) Un `WebFilter` con `Cache-Control: no-store` y `X-Content-Type-Options: nosniff`.
- **Decisión:** (b). No se agrega un log de acceso propio: Reactor Netty trae uno nativo que se activa por configuración si operación lo requiere, y el conversor de Logback lo enmascararía igual.
- **Por qué:** Lo mínimo necesario para el requisito, sin código de infraestructura que no se pidió.
- **Consecuencias y trade-offs:** Con autenticación real se incorporaría Spring Security y sus cabeceras por defecto.
- **Dónde se ve:** `SecurityHeadersFilter`.

### D-29 Pruebas del servidor: unitarias del núcleo e integración con PostgreSQL real
- **Tema:** pruebas
- **Contexto:** Hay que demostrar reglas, idempotencia y concurrencia, que dependen del motor de base de datos.
- **Alternativas consideradas:** (a) Solo pruebas con mocks: rápidas, pero no prueban bloqueos ni el índice único. (b) H2: dialecto y bloqueos distintos. (c) Unitarias para dominio, reglas, caso de uso y validador, más integración HTTP de punta a punta con Testcontainers (PostgreSQL 16), reiniciando la base con Flyway antes de cada prueba y fijando el reloj.
- **Decisión:** (c).
- **Por qué:** Cada regla del contrato tiene una prueba que la demuestra contra el motor real, incluidas 10 solicitudes concurrentes con la misma clave y 16 concurrentes desde dos cuentas.
- **Consecuencias y trade-offs:** Las pruebas requieren Docker; la suite completa tarda unos segundos más.
- **Dónde se ve:** `IasAltamarBack/src/test`.

## Lo que dejé fuera y por qué

## Si tuviera más tiempo
