# Spec 005 — Dockerización de producción y cierre de brechas P0

## Estado
**Propuesta.** Requiere aprobación explícita antes de implementar (flujo SDD del proyecto).
No se modificó código de aplicación para crear este documento.

## Contexto
La tienda está funcionalmente completa: catálogo, carrito, autenticación JWT, puntos VIP,
panel de administración, Checkout Pro de Mercado Pago con webhook firmado y reportes.
La suite está verde: **493 tests Maven** (`0 failures`, `0 errors`) y **23 tests Node**.

La auditoría técnica detectó bloqueos de arranque en Docker y brechas de seguridad e
integridad de datos que impiden considerar la aplicación lista para producción.

## Objetivos
1. `docker compose up --build` debe levantar PostgreSQL + API sin pasos manuales,
   con healthchecks reales y puertos/URLs consistentes.
2. La imagen debe ser multi-stage, no-root, basada en JRE, con `.dockerignore`
   y configuración exclusivamente por variables de entorno.
3. Cerrar las brechas P0 detectadas en autenticación, reset de contraseña,
   uploads, simulación de Mercado Pago, stock y puntos.
4. Mantener compatibilidad total: mismos endpoints, mismos flujos de compra y
   tests ejecutándose en H2 con `@ActiveProfiles("test")`.

## No objetivos (backlog posterior)
- Nuevas funcionalidades de e-commerce (wishlist, reviews, cupones, email marketing).
- Migración completa de montos `Double` a `BigDecimal`.
- Reescritura del frontend o incorporación de frameworks.
- Sustituir la blacklist JWT en memoria por Redis.
- Cambiar el proveedor de pagos o el flujo de Checkout Pro.

## Requisitos

### R1. Configuración por entorno
- `DB_SSLMODE` configurable: `disable` para PostgreSQL local en Docker,
  `require` para PostgreSQL gestionado en producción.
- Perfiles `dev` y `prod` además de `test`.
- El perfil `prod` debe fallar al arrancar si:
  - `MP_SIMULATION_ENABLED=true`
  - `JWT_SECRET` tiene menos de 32 bytes
  - faltan `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET`
    o `MP_NOTIFICATION_URL`
- `.env.example` versionado sin secretos; `.env` y variantes siguen ignorados.
- `APP_PORT` (default `8080`) debe ser la única fuente del puerto publicado y de
  `FRONTEND_BASE_URL`; `MP_NOTIFICATION_URL` debe documentarse como URL pública
  (túnel/dominio) para pagos reales.

### R2. Docker
- Builder `eclipse-temurin:17-jdk-alpine`; runtime `eclipse-temurin:17-jre-alpine`.
- Usuario no-root `app`, propietario del JAR y de `/app/uploads`.
- `HEALTHCHECK` contra `/actuator/health` (ver R5).
- `.dockerignore` con `target/`, `.git/`, `.idea/`, `uploads/`, `.env*`, `docs/`,
  `specs/`, `MEMORY.md`, `dependency-tree.txt`.
- `docker-compose.yml` local:
  - PostgreSQL con `restart: unless-stopped`, healthcheck y volumen nombrado.
  - API con `depends_on: service_healthy`, `init: true`, límites de log,
    volumen nombrado para uploads y `APP_PORT`.
  - `SPRING_PROFILES_ACTIVE=dev`; simulación permitida solo en local.
- `docker-compose.prod.yml`:
  - Sin puerto de PostgreSQL publicado.
  - `SPRING_PROFILES_ACTIVE=prod`, `MP_SIMULATION_ENABLED=false`,
    `DB_SSLMODE=require`.
  - Secretos por variables de entorno, nunca en la imagen ni en el repositorio.

### R3. Seguridad
- `UserDetailsServiceImpl` debe rechazar usuarios con `activo=false`.
  Un token emitido antes de la desactivación también debe devolver `401`.
- Rate limiting en `POST /api/auth/login`, `/register`, `/forgot-password` y
  `/reset-password` (por IP; respuesta `429`). En una sola instancia puede ser
  en memoria; Redis queda para P1.
- Recuperación de contraseña:
  - `SecureRandom` en lugar de `java.util.Random`.
  - Token hasheado en base de datos (SHA-256), nunca en texto plano.
  - Sin loguear el código OTP en el perfil `prod`.
  - Expiración de 15 minutos y límite de intentos.
  - En producción, si no hay proveedor de email configurado, responder `503`
    en lugar de simular el envío por logs.
- Uploads:
  - Allowlist de extensiones `png`, `jpg`, `jpeg`, `webp`, `gif`.
  - Validación real de imagen (decodificación), no solo `Content-Type`.
  - Nombre canónico generado por el servidor; se rechaza SVG y HTML.
  - `obtenerImagen` normaliza la ruta y confina el archivo a `uploads/`.
- Eliminar de `modal_pago.js` el formulario que recolecta número de tarjeta,
  CVV, vencimiento y titular (aunque sea "simulado"). El checkout de tarjeta
  ocurre únicamente dentro de Mercado Pago.
- `/actuator/**` solo expone `health` públicamente; el resto requiere rol.
- Swagger/OpenAPI deshabilitado en `prod`.

### R4. Integridad de datos
- `VentaService.eliminar` debe restaurar stock y puntos (transición segura a
  `Cancelada`) antes del borrado lógico; las ventas ya terminales solo se
  desactivan.
- `ClienteService.agregarPuntos` / `restarPuntos` deben usar bloqueo pesimista
  o un `UPDATE` atómico para no perder puntos bajo webhooks concurrentes.
- Tests de concurrencia para puntos y stock.

### R5. Operación y observabilidad
- Agregar `spring-boot-starter-actuator` con `health` e `info`.
- `spring.jpa.show-sql=false` en `prod`; logging estructurado mínimo.
- `GlobalExceptionHandler` para `MethodArgumentNotValidException`,
  `ConstraintViolationException` e `IllegalArgumentException` (`400`, no `500`).
- Documentar arranque, variables, healthcheck y backup de PostgreSQL en el README.

## Criterios de aceptación
- [ ] `docker compose up --build` deja la API `healthy` y `GET /actuator/health` = `UP`.
- [ ] Un usuario desactivado recibe `401` tanto al loguearse como al usar un token previo.
- [ ] `/api/auth/login` responde `429` tras el umbral configurado.
- [ ] El reset de contraseña funciona sin exponer el código en logs de `prod`.
- [ ] Un upload `.html`/`.svg` es rechazado y no se sirve públicamente.
- [ ] Una ruta maliciosa en `/api/imagenes/**` no permite leer archivos fuera de `uploads/`.
- [ ] `MP_SIMULATION_ENABLED=true` con perfil `prod` impide el arranque.
- [ ] Borrar una venta devuelve el stock; dos webhooks concurrentes no duplican ni pierden puntos.
- [ ] `./mvnw test` (H2) y `node --test src/test/js/*.test.js` siguen verdes.
- [ ] Sin regresiones en Efectivo, Transferencia, Crédito, Débito y QR.

## Riesgos y mitigaciones
| Riesgo | Mitigación |
|---|---|
| Rate limiting en memoria no es distribuido | Documentar Redis/Bucket4j como P1; una instancia en P0. |
| Flyway no entra en P0 para no romper la BD existente | Mantener `ddl-auto=update` en P0; baseline Flyway en P1. |
| Imágenes históricas con extensiones fuera de la allowlist | Validar solo en escritura nueva; no borrar archivos existentes. |
| Cambios en autenticación pueden afectar login | Tests unitarios e integración H2 antes de tocar el flujo. |
| `BigDecimal` queda pendiente y persisten redondeos | Registrar como deuda P1 con plan de migración. |
