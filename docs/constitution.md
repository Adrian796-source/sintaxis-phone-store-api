# Constitución del Proyecto: Sintaxis Phone Store API

Este documento define los principios innegociables y las reglas arquitectónicas del proyecto. Cualquier agente de IA (OpenCode) debe leer y respetar estrictamente estas normas antes de escribir código.

## 1. Arquitectura Backend
- Uso estricto del patrón **MVC** (Controller -> Service -> Repository) con Spring Boot 3.x.
- **No se permite** lógica de negocio en los controladores; toda la lógica debe residir en la capa de Servicio.
- Uso de DTOs (`RequestDTO` y `ResponseDTO`) para la transferencia de datos. **Nunca** exponer las Entidades de la base de datos directamente.

## 2. Seguridad y Encriptación
- Todos los endpoints de escritura (POST, PUT, DELETE) deben estar protegidos con JWT y roles (`ADMIN`, `EMPLEADO`).
- Solo los GET de productos (catálogo) son públicos.
- **Cifrado de Credenciales:** El único método de encriptación permitido y soportado para las contraseñas de los usuarios es **BCrypt (`BCryptPasswordEncoder`)** a través de Spring Security. Está prohibido el uso de texto plano o algoritmos no seguros.
- El backend tiene la última palabra: Si un usuario no tiene el rol adecuado, la petición debe ser rechazada con un error `403 Forbidden` usando `@PreAuthorize`.

## 3. Base de Datos
- Uso de PostgreSQL **exclusivamente** en el runtime de desarrollo local (`dev`) y producción.
- Las entidades deben usar JPA/Hibernate.
- Las relaciones deben ser explícitas (`@OneToMany`, `@ManyToOne`) y documentadas.
- **Aislamiento de tests:** PostgreSQL nunca debe usarse para tests automatizados ni para verificaciones de funcionalidades realizadas por IA. Esas ejecuciones deben usar H2 en memoria (`jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`) con el perfil `test`.

### 3.1 Matriz de Entornos (dev / docker / prod) — Nunca Mezclar
- **`dev`** = app local en `http://localhost:8080` + PostgreSQL local en `localhost:5432` (base `sintaxisdb_dev`). El host es **fijo** en `application-dev.yml`; `DB_HOST` para dev siempre es `localhost`, jamás `postgres`.
- **`docker`** = app en contenedor (8080→8081) + servicio interno `postgres:5432` (base `sintaxisdb_docker`). El host es **fijo** en `application-docker.yml`; `postgres` solo es válido dentro de Docker, jamás `localhost`.
- **`prod`** = despliegue real con PostgreSQL gestionado (perfil `prod`, `ddl-auto=validate`).
- **Regla de instancia única:** durante desarrollo/auditoría solo puede correr UNA instancia (dev **o** docker), nunca ambas. `EnvironmentGuard` falla el arranque si `dev` corre dentro de Docker, si `docker` apunta a `localhost`, o si ambos perfiles están activos a la vez.
- **Sin re-inserción de datos:** `spring.sql.init.mode=never` en dev y docker. No hay `data.sql`/`import.sql` que pueda recrear Clientes borrados. Toda reaparición de registros eliminados debe investigarse como un cruce de entornos.
- **Archivos de configuración:** `application.yml` (base, sin secretos), `application-{dev,docker}.yml` (reales, solo placeholders `${...}`), `application-{dev,docker}-example.yml` (plantillas para GitHub con `CHANGE_ME`). Los secretos reales viven únicamente en `.env` (ignorado por Git).
- **Codificación:** JDK 17 + UTF-8 obligatorio en todo el proyecto (propiedades de `pom.xml`).

## 4. Testing
- No se acepta código sin tests. Se debe usar JUnit 5 y Mockito para la capa de servicios y controladores.
- **Perfil de test obligatorio:** todas las clases de test que levanten un contexto de Spring deben declarar `@ActiveProfiles("test")` y ejecutarse contra H2 en memoria, garantizando que `mvn test` jamás conecte ni modifique PostgreSQL.
- **Datos de prueba aislados:** cualquier usuario admin, empleado o cliente temporal requerido para verificar una funcionalidad debe crearse exclusivamente dentro del scope de test (H2) o mediante `@Profile("test")`. Está prohibido persistirlo en PostgreSQL o hardcodearlo en `src/main` (`CommandLineRunner`, `DataInitializer`, `data.sql`, `application.yml` o código Java).
- **Secretos y credenciales:** las credenciales y secretos deben provenir de variables de entorno o placeholders `${...}`; nunca deben hardcodearse en `src/main`.
- **Verificación en navegador:** debe apuntar únicamente a `http://localhost:8080` y usar una sesión aislada/incógnito, sin perfiles personales del navegador ni almacenamiento compartido.
- Antes de dar una tarea por terminada, el agente debe ejecutar `mvn test` y verificar que todos los tests sigan pasando (`BUILD SUCCESS`).
- **Chequeo de seguridad mínimo:** verificar que se mantienen `BCryptPasswordEncoder`, la protección de endpoints por rol (`ROLE_ADMIN` vs `ROLE_CLIENTE`) y los placeholders de entorno para secretos.

## 5. Frontend y Diseño Visual
- Interfaz en **HTML, CSS y JS Vanilla**. Está prohibido usar frameworks (React, Angular) o librerías de CSS (Bootstrap, Tailwind).
- Todo el frontend debe residir en `src/main/resources/static/`.
- El diseño debe seguir estrictamente el estilo **"Kyū Dark Mode"** (fondo oscuro profundo, acentos neón en cyan `#38BDF8` y rosa `#F43F5E`, responsive para móviles).

## 6. Uso de IA y Flujo de Trabajo (SDD)
- Todo desarrollo debe seguir el flujo **SDD** (Spec -> Plan -> Tasks -> Implement). La IA no escribe código sin una especificación aprobada.
- Al terminar una tarea, la IA debe actualizar el archivo `MEMORY.md` marcando lo completado y lo pendiente.

## 7. Principio de No-Regresión (Innegociable)
Preservación de la funcionalidad existente: Antes de implementar cualquier nueva funcionalidad, debes analizar si el cambio propuesto puede romper código o lógica que ya está funcionando correctamente. Si detectas un riesgo de conflicto o error, debes detenerte y proponer una alternativa más segura.

Notificación y justificación: Si encuentras una forma de implementar lo nuevo sin afectar lo anterior, debes avisarme y explicarme detalladamente por qué esa implementación es segura (ej. "Este cambio no afecta la herencia de productos porque...").

Política de "No tocar": Si una funcionalidad existente (como el login, la creación de productos o el carrito) ya está estable y pasando los tests, no debe ser modificada a menos que sea estrictamente necesario para la nueva tarea.

## 8. Integridad Referencial y Protección contra Regresiones (Cero Rupturas Indirectas)
- Está estrictamente prohibido introducir código, refactorizaciones o cambios en clases fuertemente acopladas o relacionadas bidireccionalmente (como `Usuario`, `Cliente`, `Venta`) que puedan romper indirectamente funcionalidades ya logradas.
- Antes de modificar métodos críticos de eliminación o persistencia en cascada, se deben auditar todas las referencias cruzadas y optar por diseños seguros (como borrado lógico o desvinculación explícita de referencias) para garantizar la integridad referencial, el historial de ventas y la estabilidad del sistema.

## 9. Seguridad Visual y de Almacenamiento (Frontend)
- La interfaz de usuario **NUNCA** debe mostrar componentes de administración (botones de panel, formularios de creación/edición) a menos que `sessionStorage` contenga un token válido, una expiración futura y el rol sea explícitamente `ADMIN` o `EMPLEADO`.
- Las validaciones de visibilidad en JavaScript deben ser estrictas: `if (rol !== 'ADMIN' && rol !== 'EMPLEADO') { ocultar(); return; }`.
- **Prohibido** usar variables intermedias que puedan fallar o quedar indefinidas al evaluar los roles (esto evita que el botón de "Panel Admin" se muestre por error a los clientes).
- **Sesión exclusivamente en `sessionStorage`:** JWT, rol, email, `idCliente`, VIP/puntos y expiración (`sintaxis_sesion_expira`) no deben persistirse en `localStorage`; al cerrar pestaña/navegador la sesión se pierde y Ctrl+F5 en la misma pestaña la conserva. Las claves legadas de auth en `localStorage` (y el alias `sintaxis_session_expira`) se purgan al arrancar. Cualquier “recordarme” futuro debe ser opt-in y separado.
- **Carrito solo con datos de producto:** `localStorage` puede guardar el carrito aislado por usuario (`carrito_<idCliente>`/email, nunca el JWT) exclusivamente con campos de producto (`idProducto`, `nombre`, `precio`, `cantidad`, `stock`, `imagenUrl`). Se debe sanitizar con lista blanca al agregar, cargar y migrar; el carrito legado global se migra solo tras login real con `idCliente` coincidente (si no, se descarta) y se limpia en logout/expiración/inactividad/venta exitosa.
- **Prohibido persistir datos de pago:** número de tarjeta, CVV, vencimiento, titular, CBU/alias, tokens de pago o franquicias (`sintaxis_brand_*`) jamás deben escribirse en `localStorage` ni `sessionStorage`. La UI no debe leer franquicias desde almacenamiento; solo puede mostrar datos provenientes de la respuesta del backend/pasarela. Los CTA públicos de la landing no deben cerrar la sesión; “Mi Perfil” sigue requiriendo autenticación.

## 10. Seguridad y Validación en Medios de Pago (Mercado Pago y Pasarelas)
- **Validación Estricta de Payloads de Pago:** Todos los métodos de pago asociados a pasarelas externas o integraciones (como Mercado Pago: `MERCADO_PAGO_CREDITO`, `MERCADO_PAGO_DEBITO`, `MERCADO_PAGO_TRANSFERENCIA`, `MERCADO_PAGO_QR`) deben validarse estrictamente tanto en el cliente como en el backend (`VentaRequestDTO` / `VentaService`). Está prohibido aceptar cadenas vacías, nulos o valores arbitrarios no reconocidos.
- **Transaccionalidad e Integridad de Inventario:** El procesamiento de cualquier venta con medios de pago digitales debe garantizar el control atómico del stock (descuento inmediato en base de datos) y la persistencia segura del estado de la transacción para evitar doble cobro, pérdida de stock o desincronización en el historial del cliente.
- **Aislamiento de Credenciales y Secretos:** Si se configuran tokens, Client IDs o Client Secrets de Mercado Pago, estos jamás deben ser hardcodeados en el código fuente frontend ni expuestos en repositorios públicos; deben gestionarse mediante variables de entorno (`application.yml` / variables de sistema).

## 11. Integración Real de Mercado Pago (Checkout Pro)
- **Checkout Pro obligatorio para pagos online:** tarjeta de crédito, débito y QR deben usar el SDK oficial de Mercado Pago (`PreferenceClient`) para crear preferencias reales. Queda prohibido simular preferencias, códigos QR o cobros.
- **Cero datos de tarjeta en el proyecto:** el frontend no debe recolectar número de tarjeta, CVV, vencimiento ni titular. Esos datos se ingresan exclusivamente en el checkout seguro de Mercado Pago. Solo la `public-key` puede exponerse al navegador.
- **Integridad de montos:** la preferencia se construye server-side desde la venta persistida. Nunca se confía en precios del navegador; si existe descuento, el monto total de la preferencia debe coincidir exactamente con el total de la venta.
- **Confirmación por webhook firmado:** la venta solo pasa a `Pagada` cuando `POST /api/webhooks/mercadopago` valida `x-signature` con `MP_WEBHOOK_SECRET` y consulta el pago en Mercado Pago server-side. Los parámetros de retorno del navegador nunca confirman un pago.
- **Estados e idempotencia:** `approved`/`processed` → `Pagada`; `pending`/`in_process`/`processing`/`authorized` → `Pendiente`; `rejected`/`failed` → `Rechazada`; `cancelled`/`canceled` → `Cancelada`; `refunded` → `Reembolsada`; `charged_back` → `Contracargo`. Webhooks duplicados o fuera de orden no deben duplicar puntos, stock ni cobros.
- **Flujos offline preservados:** `EFECTIVO` y `TRANSFERENCIA` crean ventas `Pendiente` confirmadas manualmente por Admin/Empleado.
- **Configuración por entorno:** `MP_ACCESS_TOKEN`, `MP_PUBLIC_KEY`, `MP_WEBHOOK_SECRET`, `MP_NOTIFICATION_URL` y `FRONTEND_BASE_URL` provienen de variables de entorno. Sandbox usa `TEST-...`; producción usa `APP_USR-...`.
- **Fail-fast en producción:** el perfil `prod` no debe arrancar si `MP_SIMULATION_ENABLED=true` o si faltan `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET` o `MP_NOTIFICATION_URL` (`ProductionSafetyValidator`). En `dev`/`docker`/`test` la app arranca sin credenciales y conserva el fail-closed en runtime (gateway lanza al faltar token; webhook responde 401 al faltar secreto). Nunca loguear secretos ni confiar en el body del webhook: el estado siempre se consulta a Mercado Pago server-side.
- **Tests sin red:** todas las llamadas a Mercado Pago se mockean (`MercadoPagoGateway`, `MercadoPagoSignatureValidator`) y la suite corre en H2 con `@ActiveProfiles("test")`. `MercadoPagoWebhookIntegrationTest` valida el flujo completo del webhook (firma HMAC-SHA256 real, `approved`/`pending`, firma inválida, duplicado) sin credenciales ni conexiones externas.

## 12. Regla de Negocio Obligatoria de Compra (E-commerce)
- **Flujo único permitido:** Registro o Login como Cliente (`ROLE_CLIENTE`) → Selección de producto y agregado al carrito → Pago.
- **Checkout de invitado estrictamente prohibido:** Ninguna persona puede seleccionar un producto para comprar, agregarlo al carrito, abrir el carrito ni finalizar una compra sin una sesión activa de `ROLE_CLIENTE`.
- **Bloqueo inmediato en el frontend:** Si un usuario no autenticado intenta comprar, agregar al carrito o abrir el carrito, la acción debe bloquearse de inmediato y abrirse el modal de Login / Registro de clientes. Tras autenticarse, la acción intentada puede reanudarse automáticamente.
- **Vinculación obligatoria al perfil propio:** Toda venta realizada por un `ROLE_CLIENTE` debe quedar asociada de forma infalible a su propio perfil de cliente. El backend ignora cualquier `idCliente` enviado por el navegador y resuelve el cliente desde el contexto de seguridad JWT.
- **Sin clientes invitados:** El backend no debe crear clientes temporales, invitados ni registros con emails sintéticos durante el proceso de compra (no existe `crearClienteInvitado` ni lógica equivalente).
- **Backoffice preservado:** `ADMIN` y `EMPLEADO` conservan la capacidad de gestionar clientes y registrar ventas para un `idCliente` existente y activo desde el panel de administración. Esa venta no es un checkout de invitado y debe rechazarse si el cliente no existe o está inactivo.
- **Carrito aislado por sesión:** El carrito debe vaciarse obligatoriamente al cerrar sesión, por logout manual, expiración o inactividad, y tras una venta exitosa (preservándose si falla/timeout el pago online), eliminando la clave activa `carrito_<idCliente>` y restos legados para impedir la mezcla de compras entre usuarios distintos.

## Security & Data Integrity Constitution (Non-Negotiable)

1. **Zero Trust on Client Payloads:** The backend MUST NEVER trust client-supplied prices, discounts, order statuses (`Pagada`), VIP points, or user roles (`ROLE_ADMIN`, `ROLE_EMPLEADO`) on public endpoints. All financial calculations and role assignments must be resolved server-side.
2. **Strict Role-Based Access Control (RBAC):** Every new endpoint must explicitly declare access rules (`@PreAuthorize` or `SecurityConfig`). Public registration (`POST /api/auth/register`) is strictly locked to `ROLE_CLIENTE`.
3. **Concurrency & Idempotency:** Stock deductions and payment webhooks must use atomic database operations or pessimistic locking (`FOR UPDATE`) to prevent overselling and duplicate point/order processing.
4. **No Hardcoded Secrets:** Credentials, JWT secrets, database URLs, and Mercado Pago tokens must exclusively come from environment variables.
*

### 🚨 PROHIBICIÓN ABSOLUTA DE DATOS SENSIBLES EN EL CÓDIGO (INNEGOCIABLE)

1. **Cero secretos en el código:**
   Bajo ninguna circunstancia se permite escribir contraseñas, tokens, claves JWT, credenciales de base de datos, `MP_ACCESS_TOKEN`, `MP_PUBLIC_KEY`, `MP_WEBHOOK_SECRET` ni ningún otro dato sensible directamente en el código Java (`src/main/java/...`), en archivos de propiedades (`application.yml`, `application-test.yml`) ni en scripts de inicialización (`.sql`).

2. **Uso obligatorio de variables de entorno:**
   Todos los datos sensibles deben resolverse exclusivamente a través de variables de entorno. En Java se debe usar `System.getenv("NOMBRE_VARIABLE")` o `@Value("${NOMBRE_VARIABLE}")`. En Spring Boot se debe usar la sintaxis `${NOMBRE_VARIABLE}` en los archivos `.properties`.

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

## Test Database Isolation (Non-Negotiable)

- All integration tests MUST run with Spring profile `test` and use H2 in-memory database (`jdbc:h2:mem:...`).
- NEVER use `sintaxisdb_dev`, `sintaxisdb_docker`, or any external PostgreSQL in tests.
- `@ActiveProfiles` on any `@SpringBootTest` MUST include `test` (and only `test`, unless the test explicitly overrides datasource URL to H2).
- `maven-surefire-plugin` MUST set `spring.profiles.active=test` as default.
- Any test that writes to a non-H2 database is a **blocker** and must be fixed before merge.