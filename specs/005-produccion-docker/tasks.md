# Tasks 005 — Dockerización de producción y brechas P0

> Marcar solo cuando el código, los tests y la verificación estén completos.

## Fase 1 — Configuración por entorno
- [ ] T1.1 Agregar `${DB_SSLMODE:disable}` a `application.properties`.
- [ ] T1.2 Crear `application-dev.properties` y `application-prod.properties`.
- [ ] T1.3 En `prod`: `show-sql=false`, Swagger off y simulación MP off.
- [ ] T1.4 Crear `.env.example` sin secretos y documentar variables obligatorias.
- [ ] T1.5 Añadir validación de arranque para `prod` (secretos, JWT >= 32 bytes, simulación).
- [ ] T1.6 Tests de configuración y fail-fast.

## Fase 2 — Docker
- [ ] T2.1 Reescribir `Dockerfile` multi-stage con JRE, usuario `app` y `HEALTHCHECK`.
- [ ] T2.2 Crear `.dockerignore`.
- [ ] T2.3 Ajustar `docker-compose.yml` local (healthchecks, volúmenes, `APP_PORT`, logs).
- [ ] T2.4 Crear `docker-compose.prod.yml` sin puerto de DB y sin simulación.
- [ ] T2.5 Verificar `docker compose config`.
- [ ] T2.6 Smoke test `docker compose up --build` y `/actuator/health`.
- [ ] T2.7 Actualizar README con arranque, variables y backup.

## Fase 3 — Autenticación y reset
- [ ] T3.1 Rechazar usuarios `activo=false` en `UserDetailsServiceImpl`.
- [ ] T3.2 Rechazar tokens de usuarios desactivados en `JwtAuthFilter`.
- [ ] T3.3 Implementar rate limiting por IP y respuesta `429`.
- [ ] T3.4 Migrar OTP a `SecureRandom`, token hasheado y expiración de 15 min.
- [ ] T3.5 No loguear OTP en `prod`; `503` sin proveedor de email.
- [ ] T3.6 Tests: login inactivo, token previo, rate limit, reset expirado.

## Fase 4 — Uploads e imágenes
- [ ] T4.1 Extraer `ImagenStorageService` y reutilizarlo en los tres servicios.
- [ ] T4.2 Allowlist de extensiones y validación por decodificación.
- [ ] T4.3 Rechazar SVG/HTML y usar nombre canónico.
- [ ] T4.4 Normalizar y confinar rutas en `obtenerImagen`.
- [ ] T4.5 Tests de upload inválido y path traversal.
- [ ] T4.6 Verificar que las imágenes históricas siguen sirviéndose.

## Fase 5 — Integridad de datos
- [ ] T5.1 `VentaService.eliminar` restaura stock/puntos antes del borrado lógico.
- [ ] T5.2 Puntos con bloqueo pesimista o `UPDATE` atómico.
- [ ] T5.3 Tests de concurrencia para puntos y stock.
- [ ] T5.4 Verificar que ventas terminales solo se desactivan.

## Fase 6 — Frontend y operación
- [ ] T6.1 Eliminar el formulario de tarjeta simulado de `modal_pago.js`.
- [ ] T6.2 Adaptar `payment-card-form.test.js` y `checkout-flow.test.js`.
- [ ] T6.3 Reemplazar `alert()` de checkout por toasts.
- [ ] T6.4 Agregar Actuator y restringir endpoints.
- [ ] T6.5 Agregar `GlobalExceptionHandler` para validación e `IllegalArgumentException`.
- [ ] T6.6 Ejecutar `./mvnw test` y `node --test src/test/js/*.test.js`.
- [ ] T6.7 Actualizar `MEMORY.md` con el resultado final.

## Verificación final
- [ ] `docker compose up --build` desde clon limpio.
- [ ] `/actuator/health` = `UP`.
- [ ] Login inactivo `401`; rate limit `429`; upload inválido `400`.
- [ ] Compra Efectivo/Transferencia/MP sin regresiones.
- [ ] Sin secretos en imagen, repositorio ni logs.
