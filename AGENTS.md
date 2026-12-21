# Contexto del Proyecto: Sintaxis Phone Store API

## Stack Tecnológico (Backend)
- **Lenguaje:** Java 17
- **Framework:** Spring Boot 3.x
- **Seguridad:** Spring Security + JWT + Rotación / Blacklist de Tokens
- **Persistencia:** JPA / Hibernate
- **Base de Datos:** PostgreSQL (solo runtime dev/producción) / H2 en memoria (tests y verificaciones de IA)
- **Testing:** JUnit 5 + Mockito
- **Documentación:** Swagger / OpenAPI

## Estructura del Proyecto
- `/src/main/java/com/adrian/sintaxis/`: Código fuente Java.
- `/src/main/resources/static/`: Aquí se guarda el frontend (HTML, CSS, JS).
- `/docs/`: Documentación y Constitución.
- `/specs/`: Especificaciones y planes generados por IA.

## Endpoints Reales de la API
- **Autenticación:** `/api/auth/login`, `/api/auth/register`, `/api/auth/logout`, `/api/auth/cambiar-password`
- **Productos:** `/api/celulares`, `/api/accesorios`, `/api/subcategorias` (GET público, POST/PUT/DELETE protegidos).
- **Clientes y Ventas:** Protegidos por roles de ADMIN, EMPLEADO y CLIENTE.
- **Medios de Pago y Pasarelas Agnósticas:** Soporte integrado para Efectivo y pasarelas de pago (`MERCADO_PAGO_CREDITO`, `MERCADO_PAGO_DEBITO`, `MERCADO_PAGO_TRANSFERENCIA`, `MERCADO_PAGO_QR`), con validación estricta y aislamiento de secretos.

## Matriz de Entornos (dev / docker / prod) — Nunca Mezclar
- **`dev`** = app local en `http://localhost:8080` + PostgreSQL local en `localhost:5432` (base `sintaxisdb_dev`). El host es **fijo** en `application-dev.yml`; `DB_HOST` para dev siempre es `localhost`, jamás `postgres`.
- **`docker`** = app en contenedor (puerto 8080 mapeado a 8081) + servicio interno `postgres:5432` (base `sintaxisdb_docker`). El host es **fijo** en `application-docker.yml`; `postgres` solo es válido dentro de Docker, jamás `localhost`.
- **`prod`** = despliegue real con PostgreSQL gestionado (perfil `prod`, `ddl-auto=validate`).
- **Regla de instancia única:** durante desarrollo/auditoría solo puede correr UNA instancia (dev **o** docker), nunca ambas. El guard `EnvironmentGuard` falla el arranque si `dev` corre dentro de Docker, si `docker` apunta a `localhost`, o si ambos perfiles están activos a la vez.
- **Sin re-inserción de datos:** `spring.sql.init.mode=never` en dev y docker. No hay `data.sql`/`import.sql` que pueda recrear Clientes borrados.
- **Archivos:** `application.yml` (base, sin secretos), `application-{dev,docker}.yml` (reales, solo placeholders `${...}`), y `application-{dev,docker}-example.yml` (plantillas para GitHub con `CHANGE_ME`). Los secretos reales viven únicamente en `.env` (ignorado por Git).
- **Codificación:** JDK 17 + UTF-8 obligatorio en todo el proyecto (propiedades de `pom.xml`).

## Reglas para el Frontend (Lo que vas a construir)
- **Stack Frontend:** HTML5, CSS3 y JavaScript Vanilla (puro). 
- **PROHIBIDO:** No usar React, Angular, Vue, Bootstrap, Tailwind ni ninguna librería externa. Todo debe ser CSS puro.
- **Diseño:** Tema oscuro (Dark Mode), moderno, minimalista y responsive. Inspirado en la app "Kyū".
- **Consumo de API:** Usar `fetch()` nativo para comunicarse con el backend en `http://localhost:8080`.
- **Persistencia Local del Carrito:** El carrito de compras se guarda en `localStorage` bajo una clave aislada por usuario (`carrito_<idCliente>` o email como fallback; nunca el JWT) y **solo** con campos de producto (`idProducto`, `nombre`, `precio`, `cantidad`, `stock`, `imagenUrl`). Está prohibido persistir datos de pago (número de tarjeta, CVV, vencimiento, titular, CBU/alias, tokens de pago o franquicias) en `localStorage` o `sessionStorage`.
- **Sesión en `sessionStorage` (nunca `localStorage`):** El token JWT, rol, email, `idCliente`, estado VIP/puntos y expiración (`sintaxis_sesion_expira`) viven exclusivamente en `sessionStorage`, de modo que la sesión muere al cerrar la pestaña/navegador y sobrevive a Ctrl+F5 dentro de la misma pestaña. Al arrancar se purgan las claves de auth legadas de `localStorage` (incluido el alias `sintaxis_session_expira`). Si algún día existe “recordarme”, debe ser opt-in y separado; el default es `sessionStorage`.
- **Compra solo con sesión de cliente:** Si un usuario sin `sintaxis_token` en `sessionStorage` o sin rol `ROLE_CLIENTE` hace clic en un producto para comprarlo, intenta agregarlo al carrito o abre el carrito, la acción debe bloquearse de inmediato y abrirse el modal de Login / Registro de clientes. Tras el login o registro, el token se guarda en `sessionStorage` y la acción pendiente puede reanudarse automáticamente. El checkout de invitados está prohibido.
- **Seguridad Frontend:** Ocultamiento estricto de paneles y componentes de administración mediante validación estricta de roles (`ADMIN`, `EMPLEADO`) leídos desde `sessionStorage`, con validación de expiración de sesión al cargar. Los CTA públicos de la landing (como “Explorar Catálogo”) no deben cerrar la sesión; “Mi Perfil” sigue exigiendo autenticación.

## Reglas de Máxima Seguridad para E-commerce (Mercado Pago y Transacciones)
- **Validación Estricta de Payloads de Pago:** Todos los métodos de pago (incluyendo `MERCADO_PAGO_CREDITO`, `MERCADO_PAGE_DEBITO`, `MERCADO_PAGO_TRANSFERENCIA`, `MERCADO_PAGO_QR`, `EFECTIVO`) deben validarse estrictamente tanto en el cliente como en el backend (`VentaRequestDTO` / `VentaService`).
- **Integridad de Precios y Stock:** El backend nunca debe confiar en los precios enviados por el cliente; debe recalcular los subtotales y totales consultando directamente la base de datos y validar de forma atómica el stock disponible antes de confirmar la transacción.
- **Aislamiento de Credenciales y Secretos:** Está prohibido hardcodear credenciales, tokens o Client IDs de pasarelas de pago; deben residir exclusivamente en variables de entorno o `application.yml`.
- **Claridad y Transparencia en Franquicias de Pago (UX de Checkout):** Al seleccionar métodos de pago con tarjeta (crédito o débito), la interfaz de usuario debe reflejar explícitamente la marca y franquicia elegida por el usuario (Visa, Mastercard, etc.) en la retroalimentación y confirmaciones de compra, evitando confusiones genéricas con las pasarelas intermedias, y agilizando flujos como el pago en efectivo sin fricciones innecesarias (ej. cálculo de vuelto).
- **Vinculación Obligatoria e Inquebrantable de Compras y Clientes Autenticados:** Toda compra realizada por un usuario con sesión iniciada debe asociarse de forma infalible a su perfil de cliente en la base de datos (tanto mediante ID explícito como por resolución automática desde el contexto de seguridad JWT en el backend si el ID no se envía). Queda estrictamente prohibido que las compras de usuarios autenticados queden huérfanas como "clientes invitados", garantizando que su historial y acumulación de puntos VIP aparezcan siempre de forma transparente en su perfil.
- **Flujo de Compra Obligatorio y Sin Invitados:** El único flujo permitido es **Registro/Login como Cliente (`ROLE_CLIENTE`) → Selección de producto y carrito → Pago**. Está estrictamente prohibido el checkout de invitados. Ningún usuario anónimo puede seleccionar productos para comprar, agregar al carrito, abrir el carrito ni finalizar una compra. `POST /api/ventas` exige JWT de `ROLE_CLIENTE` desde la tienda; `ADMIN` y `EMPLEADO` solo pueden registrar ventas de backoffice para un `idCliente` existente y activo. El backend no debe crear clientes invitados ni temporales, y toda compra de un cliente autenticado debe vincularse exclusivamente a su propio perfil.
- **Higiene del Carrito entre Sesiones:** El carrito debe vaciarse de forma obligatoria al cerrar sesión (logout manual, expiración de token o cierre por inactividad), eliminando la clave `carrito_<idCliente>` activa y limpiando claves legadas (`sintaxis_carrito`, `carrito`) para impedir que un usuario vea o compre productos agregados por otra cuenta. Tras una venta exitosa el carrito se limpia; si falla o expira el inicio del pago online, se preserva para reintentar. El carrito legado global solo puede migrarse luego de un login exitoso cuyo `idCliente` coincida con el dueño legado capturado; si no coincide o es desconocido, se descarta sin mostrarse a nadie y nunca se usa para autenticar.
- **Cero Datos de Pago en Almacenamiento del Cliente:** Los formularios de pago viven solo en memoria y los datos de tarjeta se ingresan exclusivamente en el checkout seguro de Mercado Pago. `modal_pago.js` y `simulated-checkout.js` no deben escribir datos de pago en `localStorage`/`sessionStorage`; las marcas/franquicias legadas (`sintaxis_brand_*`) se purgan y no se leen desde almacenamiento (cualquier dato de franquicia debe venir de la respuesta del backend/pasarela).

## Integración Real de Mercado Pago (Checkout Pro)
- **Pagos online unificados:** `MERCADO_PAGO_CREDITO`, `MERCADO_PAGO_DEBITO` y `MERCADO_PAGO_QR` deben usar Checkout Pro real mediante el SDK oficial de Mercado Pago (`PreferenceClient`). Está prohibido simular preferencias, QR o cobros.
- **Sin datos de tarjeta en el frontend:** la tienda nunca debe recolectar número de tarjeta, CVV, vencimiento ni titular. El usuario debe ingresar esos datos únicamente en el checkout seguro de Mercado Pago. Solo la `public-key` puede exponerse al navegador.
- **Precios server-side:** la preferencia se construye desde la venta y sus detalles persistidos en base de datos; nunca se confía en precios enviados por el navegador. Si hay descuentos, el monto de la preferencia debe coincidir exactamente con el total de la venta.
- **Confirmación exclusiva por webhook:** ninguna venta online puede marcarse `Pagada` desde el navegador ni por parámetros de retorno. La confirmación llega únicamente por `POST /api/webhooks/mercadopago`, validando `x-signature` con el `MP_WEBHOOK_SECRET` y consultando el pago server-side.
- **Estados:** `approved`/`processed` → `Pagada`; `pending`/`in_process`/`processing`/`authorized` → `Pendiente`; `rejected`/`failed` → `Rechazada`; `cancelled`/`canceled` → `Cancelada`; `refunded` → `Reembolsada`; `charged_back` → `Contracargo`. Los webhooks duplicados o fuera de orden no deben duplicar puntos, stock ni cobros.
- **Efectivo y transferencia:** `EFECTIVO` y `TRANSFERENCIA` conservan su flujo offline: crean una venta `Pendiente` que Admin/Empleado confirma manualmente.
- **Secretos:** `MP_ACCESS_TOKEN`, `MP_PUBLIC_KEY`, `MP_WEBHOOK_SECRET`, `MP_NOTIFICATION_URL` y `FRONTEND_BASE_URL` se resuelven por variables de entorno. Sandbox usa `TEST-...`; producción usa `APP_USR-...`.
- **Modo simulación local:** `MP_SIMULATION_ENABLED=true` permite probar tarjeta/QR en desarrollo sin credenciales, mediante `simulated-checkout.html` y los endpoints `/api/pagos/simulado/**`. La página estática es pública porque el JWT viaja en `sessionStorage` y no en cookies; los endpoints de simulación siguen exigiendo JWT. Este modo reutiliza la misma máquina de estados que el webhook real, pero **nunca debe habilitarse en producción**. En producción debe ser `false` y usar Checkout Pro real.
- **Compensación ante fallos:** si falla la creación de una preferencia después de crear la venta, el backend la cancela automáticamente para devolver el stock reservado. El frontend además consulta `/api/pagos/estado` antes de crear la venta.
- **Fail-fast de producción:** `ProductionSafetyValidator` (`@Profile("prod")`) aborta el arranque si `MP_SIMULATION_ENABLED=true` **o** si faltan `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET` o `MP_NOTIFICATION_URL`. En `dev`/`docker`/`test` este validador no se registra y la app arranca sin credenciales con comportamiento fail-closed en runtime (el gateway lanza al faltar token y el webhook responde 401 al faltar secreto).
- **Prueba local del webhook (sin Mercado Pago real):** `MercadoPagoWebhookIntegrationTest` cablea el controlador, el servicio, el validador de firma real y H2, mockeando solo el gateway, y calcula firmas HMAC-SHA256 reales en el test. Es la forma de verificar el flujo completo `approved`/`pending`/firma inválida/duplicado sin credenciales ni red.
- **Tests:** todas las llamadas a Mercado Pago deben mockearse (`MercadoPagoGateway`, `MercadoPagoSignatureValidator`). La suite se ejecuta en H2 con `@ActiveProfiles("test")` y jamás abre conexiones reales a Mercado Pago. El secreto de webhook de los tests se resuelve por `System.getenv().getOrDefault("MP_WEBHOOK_SECRET", ...)` con un fallback exclusivo de test.

## Reglas de Seguridad para Testing y Verificación con IA (Innegociables)
- **Aislamiento total de PostgreSQL:** PostgreSQL está reservado exclusivamente para el runtime de desarrollo local (`dev`) y producción. Todos los tests automatizados y las verificaciones de funcionalidades realizadas por IA deben ejecutarse contra H2 en memoria (`jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`) con el perfil `test` (`@ActiveProfiles("test")`). Está prohibido que `mvn test` o cualquier verificación de IA se conecte a, lea o modifique PostgreSQL.
- **Datos de prueba exclusivos del scope de test:** Cualquier usuario administrador, empleado o cliente temporal necesario para verificar funcionalidades debe crearse exclusivamente dentro del scope de test (H2) o mediante `@Profile("test")`. Nunca debe persistirse en PostgreSQL ni hardcodearse en `src/main` (incluyendo `CommandLineRunner`, `DataInitializer`, `data.sql`, `application.yml` o código Java).
- **Secretos fuera del código:** Las credenciales, tokens y secretos (admin, JWT, Mercado Pago, base de datos) deben resolverse mediante variables de entorno o placeholders `${...}`. Está prohibido incluir credenciales reales o de prueba en `src/main`.
- **Verificación en navegador aislada:** Las verificaciones visuales o de navegador deben apuntar únicamente a `http://localhost:8080` y usar una sesión aislada/incógnito, sin perfiles personales del navegador, cookies ni almacenamiento local compartido.
- **Chequeo de seguridad mínimo antes de cerrar una tarea:** confirmar que se mantiene `BCryptPasswordEncoder`, la protección de endpoints por rol (`ROLE_ADMIN` vs `ROLE_CLIENTE`) y los placeholders de entorno para secretos, y ejecutar `mvn test` con el perfil `test` verificando `BUILD SUCCESS`.

## Reglas para la IA (Backend y Flujo de Trabajo)
- **Estado del Proyecto:** SIEMPRE debes leer el archivo `MEMORY.md` al iniciar una tarea para entender qué está hecho y qué falta. NO intentes volver a implementar funcionalidades que ya figuran como completadas.
- **Patrón de Diseño:** Siempre usar el patrón MVC (Controller -> Service -> Repository).
- **DTOs:** No mezclar Entidades con DTOs. El controlador siempre devuelve DTOs.
- **Seguridad y Encriptación:** Usar exclusivamente **BCrypt (`BCryptPasswordEncoder`)** para las contraseñas. Está prohibido cambiar el algoritmo de hashing o almacenar contraseñas en texto plano para evitar desajustes de permisos en ventas y clientes.
- **Documentación:** Documentar cada endpoint con Swagger/OpenAPI.
- **Testing:** Escribir tests unitarios con JUnit 5 y Mockito para la capa de Servicio.
- Actualización de Memoria: Cada vez que completes una tarea o implementes una nueva funcionalidad de forma exitosa, DEBES actualizar el archivo MEMORY.md marcando la tarea como completada y agregando un resumen de lo que hiciste. No se considera una tarea terminada hasta que el MEMORY.md esté actualizado.
- **Enfoque y Estándar Profesional (E-commerce / App de Escritorio):** Todas las características, flujos de usuario (como compras de invitados, manejo de carritos, modales, validaciones y gestión de inventario) y componentes deben implementarse bajo los estándares más altos de la industria para e-commerce y aplicaciones de escritorio profesionales (robustez, manejo elegante de excepciones, retroalimentación visual clara para el usuario, transacciones seguras y flujos sin fricción).
- **Protección contra Regresiones y Acoplamiento Crítico (Cero Rupturas Indirectas):** Está estrictamente prohibido introducir código, refactorizaciones o cambios en clases fuertemente acopladas o relacionadas bidireccionalmente (como `Usuario`, `Cliente`, `Venta`) que puedan romper indirectamente funcionalidades ya logradas. Antes de modificar métodos de eliminación o persistencia en cascada, se deben auditar todas las referencias cruzadas y optar preferiblemente por un diseño seguro (como borrado lógico o desvinculación explícita de referencias) para garantizar la integridad referencial y el historial del sistema.
Mapeo Completo y Colecciones Mutables: Siempre que crees o modifiques un DTO o una Entidad, verifica que todos los campos se estén mapeando (especialmente al añadir campos nuevos como apellido). Al construir listas de entidades para persistir en JPA (ej. detalles de una Venta), usa siempre colecciones mutables (como new ArrayList<>(...)) en lugar de Stream.toList(), para evitar UnsupportedOperationException al actualizar transacciones.



## Regla de Respuesta Concisa (Ahorro de Tokens)
- El asistente debe responder siempre en **inglés**, usando viñetas cortas (máximo 5–6) que resuman archivos modificados, cambios clave y resultado de los tests.
- Esta regla aplica a la respuesta final al usuario, no al trabajo interno: está prohibido omitir análisis profundo, auditoría de código, verificación de regresiones ni ejecución de tests.

## Active Security Guardrail Protocol

When planning, writing, or refactoring code, you MUST act as an active security auditor following these two rules:

1. **Auto-Enforce & Fix (Act Immediately):**
   - Whenever you create or modify endpoints, authentication, checkout flows, or database writes, automatically apply the rules in `constitution.md` (server-side validation, `@PreAuthorize`, atomic updates) and write corresponding security tests before finishing the task.
   - If you spot an existing vulnerability while working on an unrelated feature, fix it immediately and report it in your final summary under a `Security Fix` bullet.

2. **Warn & Halt on Intentional Weakening (Alert the User):**
   - If a user prompt asks to bypass authentication, trust frontend prices/roles, expose sensitive endpoints publicly, or remove concurrency locks, **DO NOT execute the insecure change immediately**.
   - Stop, display a clear `⚠️ SECURITY ALERT` explaining the exact exploit risk (e.g., privilege escalation, price tampering, race condition), and propose a secure alternative before proceeding.

## Reglas de Seguridad y No-Regresión (Obligatorio)
1. **Análisis de Impacto (Blast Radius):** Antes de modificar cualquier método de autenticación, pagos, stock o permisos, busca en todo el proyecto todas las clases que consumen o dependen de esa lógica para mantener coherencia total (ej. firmar y validar JWT con el mismo formato de clave).
2. **Prohibido usar mocks para pruebas críticas de seguridad:** Toda corrección de seguridad debe incluir un test de integración real (sin mockear la clave ni el flujo principal) que demuestre que el ataque falla y el flujo normal funciona.
3. **Congelamiento tras verificación (Stop-Loss):** Una vez corregidos los hallazgos P0/P1 y verificados con tests reales, no reabrir auditorías exploratorias infinitas a menos que se agregue una funcionalidad nueva.

### 🚨 PROHIBICIÓN ABSOLUTA DE DATOS SENSIBLES EN EL CÓDIGO (INNEGOCIABLE)

1. **Cero secretos en el código:**
   Bajo ninguna circunstancia se permite escribir contraseñas, tokens, claves JWT, credenciales de base de datos, `MP_ACCESS_TOKEN`, `MP_PUBLIC_KEY`, `MP_WEBHOOK_SECRET` ni ningún otro dato sensible directamente en el código Java (`src/main/java/...`), en archivos de propiedades (`application.yml`, `application-test.yml`) ni en scripts de inicialización (`.sql`).

2. **Uso obligatorio de variables de entorno:**
   Todos los datos sensibles deben resolverse exclusivamente a través de variables de entorno. En Java se debe usar `System.getenv("NOMBRE_VARIABLE")` o `@Value("${NOMBRE_VARIABLE}")`. En Spring Boot se debe usar la sintaxis `${NOMBRE_VARIABLE}` en los archivos `.yml`.

3. **Ubicación de los archivos de entorno:**
   Los valores reales deben residir únicamente en los archivos `.env` (para desarrollo/producción) y `.env.test` (para pruebas). Estos archivos ya están protegidos por el `.gitignore` y **nunca** deben ser rastreados por Git.

4. **Obligación al crear nuevos tests o funcionalidades:**
   Cada vez que la IA cree una nueva funcionalidad, un nuevo test unitario o de integración, **debe** usar variables de entorno para cualquier credencial, token o secreto que necesite. Queda terminantemente prohibido usar valores "quemados" (hardcodeados) incluso si son datos "de prueba". Se debe usar siempre `System.getenv().getOrDefault("MI_VARIABLE", "valor-por-defecto-solo-para-tests")` o la sintaxis `${...}`.

5. **Validación previa al commit:**
   Antes de realizar cualquier commit, la IA debe ejecutar `git diff --cached` (o revisar los archivos modificados) y verificar que no se esté subiendo ningún secreto. Si detecta uno, debe detenerse, eliminar el secreto del código y moverlo a la variable de entorno correspondiente.

6. **Sanción por incumplimiento:**
   Si la IA no está segura de si un valor es sensible, **debe asumir que lo es** y tratarlo como variable de entorno. La ambigüedad no es excusa para filtrar datos.

   ### 🚨 PROTOCOLO DE SEGURIDAD EN AUTENTICACIÓN Y ROLES (INNEGOCIABLE)

1. **Forzar Rol en Registro Público:** El endpoint `POST /api/auth/register` JAMÁS debe confiar en el rol enviado por el cliente (DTO). El backend debe forzar explícitamente el rol a `Rol.CLIENTE` (o `ROLE_CLIENTE`) antes de guardar en la base de datos. Está terminantemente prohibido permitir que un usuario se registre como `ADMIN` o `EMPLEADO` desde la interfaz pública.
2. **No Fugas de Información en Login:** El endpoint `POST /api/auth/login` debe devolver el mismo mensaje de error genérico ("Credenciales inválidas") tanto si el usuario no existe como si la contraseña es incorrecta. Está prohibido revelar si un correo electrónico está registrado o no en la base de datos.
3. **Protección en Actualización de Perfil:** Cualquier endpoint que actualice datos del usuario (ej. `PUT /api/usuarios/perfil`) debe validar que el usuario autenticado solo pueda modificar sus propios datos. El email no debe poder ser cambiado a uno que ya exista en la base de datos sin una validación estricta de unicidad.

## 🏆 PILARES DE ORO DE SEGURIDAD (INNEGOCIABLES)

1. **Zero-Trust (Confianza Cero en el Cliente):** El backend NUNCA confía en datos del frontend (precios, roles, IDs, puntos, estados). Siempre se recalculan o validan contra la base de datos y el contexto de seguridad JWT. Los puntos VIP se calculan exclusivamente con `venta.getTotal()` en el servidor.
2. **Mínimo Privilegio (RBAC Estricto):** Todo endpoint debe tener una anotación explícita (`@PreAuthorize`). Un `ROLE_CLIENTE` no puede tocar rutas de admin (`/admin/**`). Un `ROLE_EMPLEADO` no puede modificar roles ni eliminar registros críticos. Si falta la anotación, el endpoint debe denegar el acceso por defecto.
3. **Inmutabilidad del Historial:** Las ventas, pagos y movimientos de puntos NUNCA se eliminan físicamente de la base de datos. Se cancelan o reembolsan mediante cambio de estado (soft-delete). Queda prohibido el `DELETE` físico en entidades transaccionales (`Venta`, `Pago`, `MovimientoPuntos`).
4. **Validación de Entradas y Archivos:** Todo DTO debe usar `@Valid` con restricciones (`@NotNull`, `@Size`, `@Email`). Prohibido SQL nativo concatenado (usar JPA). La subida de archivos (imágenes) debe validar estrictamente la extensión (solo `.jpg`, `.png`) y el tamaño máximo permitido antes de guardarse en `uploads`.

## Regla de No-Regresión (Refuerzo)
- Antes de modificar cualquier archivo, leer `MEMORY.md` y confirmar qué está marcado como completado.
- Prohibido tocar auth-restore, cart localStorage/sessionStorage, stock atómico, pagos/webhooks y EnvironmentGuard salvo que el bug reportado esté directamente en esa área.
- Si un cambio puede afectar otra funcionalidad, detenerse, listar el blast radius y pedir confirmación antes de aplicar.
- Todo fix debe incluir test que demuestre que lo que funcionaba sigue funcionando.
