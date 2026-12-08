# Plan 005 — Dockerización de producción y brechas P0

## Estrategia
Implementar en fases pequeñas y reversibles, con tests antes o junto al cambio.
Cada fase debe dejar la suite verde y no modificar contratos de API existentes.

## Fase 1 — Configuración por entorno
**Archivos**
- `src/main/resources/application.properties`
- `src/main/resources/application-dev.properties` (nuevo)
- `src/main/resources/application-prod.properties` (nuevo)
- `src/main/resources/application.properties.example`
- `.env.example` (nuevo)
- `docker-compose.yml`, `docker-compose.prod.yml` (nuevo)

**Cambios**
- `spring.datasource.url` usa `${DB_SSLMODE:disable}`.
- `prod`: `ddl-auto=validate` solo si se acuerda Flyway; caso contrario mantener
  `update` y documentarlo como deuda. `show-sql=false`.
- `prod`: `springdoc.api-docs.enabled=false`, `springdoc.swagger-ui.enabled=false`,
  `mercadopago.simulation.enabled=false`.
- `MP_SIMULATION_ENABLED` solo se permite en `dev`.
- `APP_PORT` gobierna el puerto publicado y `FRONTEND_BASE_URL`.

**Tests**
- `ConfiguracionEntornoTest`: placeholders resueltos y defaults seguros.
- `ProduccionFailFastTest`: simulación activa en `prod` lanza excepción de arranque.

## Fase 2 — Docker
**Archivos**
- `Dockerfile`
- `.dockerignore` (nuevo)
- `docker-compose.yml`
- `docker-compose.prod.yml`
- `README.md`

**Cambios**
- Multi-stage JDK → JRE alpine, usuario `app`, `HEALTHCHECK`.
- `.dockerignore` para reducir contexto y evitar secretos.
- Compose local y de producción separados; volúmenes nombrados para PostgreSQL
  y uploads; healthchecks; límites de log; `init: true`.
- `ENTRYPOINT` con `-XX:MaxRAMPercentage=75` y `-Duser.timezone=America/Argentina/Buenos_Aires`.

**Verificación**
- `docker compose config` sin errores.
- `docker compose up --build` + `curl http://localhost:${APP_PORT}/actuator/health`.
- Smoke test manual: catálogo, login cliente, compra Efectivo, panel admin.

## Fase 3 — Autenticación y reset
**Archivos**
- `security/UserDetailsServiceImpl.java`
- `security/JwtAuthFilter.java` (si hace falta)
- `service/AuthService.java`
- `repository/UsuarioRepository.java`
- `security/RateLimitFilter.java` (nuevo)
- `security/SecurityConfig.java`
- Tests: `UserDetailsServiceImplTest`, `AuthServiceTest`, `SecurityConfigTest`

**Cambios**
- Rechazar `activo=false` en login y en la carga por token.
- Rate limiting por IP para endpoints de autenticación.
- `SecureRandom`, token hasheado y expiración de 15 minutos.
- No loguear OTP en `prod`; `503` si no hay proveedor de email.

**Tests**
- Login de usuario inactivo → `401`.
- Token previo de usuario desactivado → `401`.
- Sexto intento de login → `429`.
- Reset con token expirado → `400` (no `500`).

## Fase 4 — Uploads e imágenes
**Archivos**
- `service/ProductoService.java`
- `service/CelularService.java`
- `service/AccesorioService.java`
- `service/ImagenStorageService.java` (nuevo, para eliminar duplicación)
- Tests de servicios y controladores

**Cambios**
- Extraer almacenamiento y validación a un único servicio.
- Allowlist de extensiones y validación por decodificación de imagen.
- Nombre canónico; rechazo de SVG/HTML.
- Normalización y confinamiento de ruta en `obtenerImagen`.
- No eliminar archivos históricos.

**Tests**
- Upload `.html`/`.svg` → `400`.
- `GET /api/imagenes/..%2F..%2Fetc%2Fpasswd` → `404`.
- Imagen válida PNG → `200` con `Content-Type` correcto.

## Fase 5 — Integridad de datos
**Archivos**
- `service/VentaService.java`
- `service/ClienteService.java`
- `repository/ClienteRepository.java`
- Tests: `VentaServiceTest`, `ClienteServiceTest`, integración H2

**Cambios**
- `eliminar` transiciona a `Cancelada` (restaura stock/puntos) y luego marca inactiva.
- Puntos con bloqueo pesimista o `UPDATE` atómico.
- Tests de concurrencia con dos ventas del mismo cliente.

## Fase 6 — Frontend y operación
**Archivos**
- `static/modal_pago.js`
- `static/app.js` (solo errores de checkout si aplica)
- `src/test/js/payment-card-form.test.js`
- `pom.xml` (Actuator)
- `exception/GlobalExceptionHandler.java` (nuevo)
- `README.md`

**Cambios**
- Eliminar el formulario de tarjeta simulado y adaptar tests.
- Reemplazar `alert()` de checkout por toasts existentes.
- Actuator `health/info`; permitir solo `health` en `SecurityConfig`.
- Handler global de validación/`IllegalArgumentException`.

## Orden de ejecución y rollback
1. Fase 1 + tests de configuración.
2. Fase 2 + smoke test Docker.
3. Fase 3 + tests de seguridad.
4. Fase 4 + tests de uploads.
5. Fase 5 + tests de concurrencia.
6. Fase 6 + tests Node.

Cada fase se puede revertir de forma independiente. No se eliminan columnas ni
datos; los cambios de esquema quedan fuera de P0.

## Métricas de éxito
- 0 fallos en `./mvnw test` y en `node --test src/test/js/*.test.js`.
- `docker compose up --build` reproducible desde un clon limpio.
- `/actuator/health` `UP` y aplicación accesible en `APP_PORT`.
- Sin secretos en imagen, repositorio ni logs.
