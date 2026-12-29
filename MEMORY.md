# MEMORY - Estado del Proyecto: Sintaxis Phone Store API

## Última Actualización: Toggle mostrar/ocultar contraseña en login y registro

- [x] **HTML (`index.html`):** `#loginPassword`, `#regPassword` y `#regPasswordConfirm` quedan dentro de `.password-field` con botón `type="button"` (`.password-toggle`, `data-action="toggle-password"`, `data-password-target="..."`, `aria-label="Mostrar contraseña"`, `aria-pressed="false"`, icono `aria-hidden`); labels `for`/`id` y IDs únicos preservados; política mínima de 6 caracteres sin cambios.
- [x] **JS (`app.js`):** nuevo helper `alternarVisibilidadPassword(input, boton)` que alterna `type` `password`/`text`, actualiza `aria-label`, `aria-pressed` e icono sin loguear valores; conectado por delegación en `ejecutarAccionClick` (`case 'toggle-password'`). Flujo de login y comparación de confirmación intactos.
- [x] **CSS (`styles.css`):** estilos `.password-field`/`.password-toggle` acordes al tema oscuro, con `:hover` y `:focus-visible` visible; inputs con padding derecho para el botón. Cache-busting actualizado a `styles.css?v=20261228-password-toggle` y `app.js?v=20261228-password-toggle`.
- [x] **Tests:** nuevo `src/test/js/password-toggle.test.js` (3 casos: toggle bidireccional de `type`/ARIA/icono, independencia entre los tres campos, presencia/accesibilidad/IDs únicos en `index.html`); el test existente de mismatch de registro sigue pasando. `node --check` OK; JS **96 pass**; `./mvnw clean compile` BUILD SUCCESS; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors, 0 skipped**.
- [x] **Sin tocar:** backend/API/validadores, auth-restore, carrito localStorage/sessionStorage, panel admin, stock crítico, pagos/webhooks, `EnvironmentGuard`, encoding/JDK/env, Docker ni aislamiento H2/test.

## Actualización Anterior: Confirmación de contraseña en registro público

- [x] **HTML (`index.html`, `#registerForm`):** agregado campo `#regPasswordConfirm` con label `Repetir contraseña *`, `required`, `minlength="6"`, `autocomplete="new-password"` y mismo estilo que `#regPassword`; política de contraseña (mínimo 6) sin cambios.
- [x] **JS (`app.js`, `ejecutarRegistroPublico`):** antes del fetch compara `regPassword` y `regPasswordConfirm`; si no coinciden muestra `"Las contraseñas no coinciden"` en `#registerErrorMsg`, bloquea el envío y conserva los valores; si coinciden limpia el error previo y continúa el flujo normal. Sin logs de contraseñas.
- [x] **Tests:** nuevo `src/test/js/register-confirm-password.test.js` (mismatch bloquea submit y muestra error conservando campos; match envía payload con `password` y sin campo extra, limpia error y guarda sesión); `csp-static.test.js` incluye `regPasswordConfirm: new-password`. `node --check` OK; JS **93 pass**; `./mvnw clean compile` BUILD SUCCESS; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors, 0 skipped**.
- [x] **Cache-busting:** `index.html` actualiza `app.js?v=20261228-register-confirm`; sin cambios de layout ni backend/DTOs.
- [x] **Sin tocar:** auth-restore, carrito localStorage/sessionStorage, panel admin, stock crítico, pagos/webhooks, `EnvironmentGuard`, encoding/JDK/env, Docker ni aislamiento H2/test.

## Actualización Anterior: Fix métrica "Activos en Catálogo" en vista pública/CLIENTE

- [x] **Frontend (`app.js`, `actualizarMetricas`):** si el catálogo tiene productos pero el payload no incluye el campo `activo` (proyección pública/CLIENTE), la métrica muestra `"—"` en lugar de un falso `0`; para ADMIN/EMPLEADO con `activo` presente sigue mostrando el conteo real de `activo=true`. Catálogo vacío conserva `0` (semánticamente correcto).
- [x] **Sin cambios de contrato/seguridad:** no se tocaron DTOs ni backend; `activo` y `stockMinimo` siguen ausentes en respuestas públicas/CLIENTE.
- [x] **Cache-busting:** `index.html` actualiza `app.js?v=20261228-metric-activos`; sin cambios de layout.
- [x] **Tests:** nuevo `src/test/js/catalog-metrics.test.js` con 3 casos (público sin `activo` → `—`, ADMIN con `activo` true/false → conteo real, vacío → `0`). `node --check` OK en JS y tests; `node --test src/test/js/*.test.js` → **91 pass**; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors, 0 skipped**.
- [x] **Sin tocar:** auth-restore, carrito localStorage/sessionStorage, panel admin, stock crítico, pagos/webhooks, `EnvironmentGuard`, encoding/JDK/env, Docker ni aislamiento H2/test.

## Actualización Anterior: Limpieza segura de SonarCloud (S3504 + S7741, 6 issues; quedan 77)

- [x] **JS (`app.js:1-4`, `javascript:S3504`):** reemplazadas las 4 declaraciones top-level `var` por `let` (`celularesGlobal`, `accesoriosGlobal`, `categoriaActiva`, `subcategoriaActiva`), conservando la inicialización desde `window.*` y la mutación compartida. Elimina el conflicto introducido al corregir S2703 sin crear globals implícitos.
- [x] **JS (`app.js:495-496`, `javascript:S7741`):** comparación directa `celularesGlobal !== undefined` / `accesoriosGlobal !== undefined` (variables declaradas en el mismo archivo), manteniendo el fallback a `[]` y la validación con `Array.isArray`.
- [x] **Cache-busting:** `index.html:945` actualiza `app.js?v=20261228-sonar-cleanup-2`; sin cambios de layout, labels ni CSS.
- [x] **Verificación:** `node --check` OK en `app.js` y los 15 tests JS; `node --test src/test/js/*.test.js` → **88 pass**; `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors, 0 skipped**; smoke dev local (`http://localhost:8080`, perfil `dev`, PostgreSQL local): `/` 200, `/app.js?v=...` 200, `/api/celulares` 200 y `/api/accesorios` 200 (instancia detenida al terminar). Los tests JS existentes cubren filtros de catálogo, persistencia del carrito tras recarga/Ctrl+F5 y Stock Crítico; no se tocó esa lógica.
- [x] **Sin tocar:** auth-restore, carrito localStorage/sessionStorage, panel admin funcional, stock crítico, pagos/webhooks, `EnvironmentGuard`, encoding/JDK/env, Docker ni aislamiento H2/test.
- [ ] **Restantes (77, reportar para Accept/False Positive):** `java:S1452` (27 wildcards de contrato API/ResponseViews), `javascript:S3776` (15 complejidad en auth/ventas/admin), `java:S1135` (7 falsos positivos por "todo/TODO" en español), `css:S9440` (5 reduced-motion), `css:S9449` (5 `transition: all`; cambiarlo puede alterar animaciones), `java:S3776` (3 complejidad en `VentaService`), `css:S4666` (2 selectores duplicados), `Web:S6819` (2 `role="dialog"` sin migrar a `<dialog>`), `css:S7924` (2 contraste en `index.html`), `java:S5961` (1 test RBAC con 28 aserciones), `css:S1874` (`word-break: break-word`), `javascript:S1479` (switch de 57 casos), `javascript:S3735` (`void` fire-and-forget), `javascript:S1874` (`document.write`), `java:S6809` (`this.listarTodas()` en `@Transactional` activo), `Web:S7927` (`aria-label` no contenido en texto visible), `javascript:S6582` (`subcategoriaId || (...)` con semántica `null`/`undefined` intencional), `javascript:S7785` (top-level await en script clásico). Ninguno de estos se forzó por riesgo de cambio de contrato/comportamiento o ser falso positivo.

## Actualización Anterior: Limpieza segura de SonarCloud (S2703 + S3358 en frontend, 22 issues)

- [x] **JS (`app.js`, `javascript:S2703`):** declaraciones top-level explícitas con `var` para `celularesGlobal`, `accesoriosGlobal`, `categoriaActiva` y `subcategoriaActiva` (inicializadas desde `window.*`), eliminando las 4 asignaciones implícitas a globals sin cambiar el estado compartido ni los tests VM.
- [x] **JS (`app.js`, `javascript:S3358`):** extraídos los 18 ternarios anidados a variables/`if/else` equivalentes en `crearTarjetaProducto`, `obtenerProductoPorIdTipo`, confirmación de compra, perfil VIP/cliente, historial de compras, tabla admin de productos/ventas, imagen por defecto admin, `contarProductosDeSubcategoria` y detalle de producto. Salida HTML, textos y estilos idénticos.
- [x] **Cache-busting:** `index.html` actualiza `app.js?v=20261228-sonar-cleanup` (sin cambios de layout ni labels).
- [x] **Verificación:** `node --check` OK en JS y tests; `node --test src/test/js/*.test.js` → **88 pass**; `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors**.
- [x] **Sin tocar:** auth-restore, carrito localStorage/sessionStorage, panel admin funcional, stock crítico, pagos/webhooks, `EnvironmentGuard`, encoding/JDK/env, Docker ni aislamiento H2/test.
- [ ] **Restantes (reportados para Accept/False Positive):** se mantienen `java:S1452` (wildcards de contrato API/ResponseViews), `java:S1135` (8 falsos positivos por la palabra española "todo/TODO" en comentarios), `java:S6809` (auto-invocación `listarTodas()` dentro de `@Transactional(readOnly=true)` ya activo en `listarPorTipo`, semánticamente equivalente), `java:S3776`/`javascript:S3776` (complejidad en auth/ventas/admin), `java:S5961` (test RBAC con 28 aserciones), `javascript:S3735` (`void` intencional fire-and-forget), `javascript:S1874` (`document.write`), `javascript:S7785` (top-level await), `javascript:S1479` (switch 57 casos), `javascript:S6582` restante en `subcategoriaId` (semántica `||` intencional), CSS/HTML (`css:S9440` reduced-motion, `css:S9449` transition-all, `css:S4666` selectores duplicados, `css:S7924` contraste, `css:S1874` `break-word`, `Web:S6819`/`Web:S7927` diálogos/aria-label).

## Actualización Anterior: Limpieza segura de Code Smells de SonarCloud (~70 de 170 issues)

- [x] **Java main:** eliminados imports sin uso en `IVentaService` (`java:S1128`); constantes para literales duplicados en `SecurityConfig` (`/api/ventas/**`), `AuthService` (`America/Argentina/Buenos_Aires`), `MercadoPagoService` (`Pendiente`, `SINTAXIS-`) y `VentaService` (`Entregada`, `EFECTIVO`, `MERCADO_PAGO_QR`, `Producto no encontrado con id: `, reutilización de `ESTADO_PENDIENTE`/`ESTADO_PAGADA`) (`java:S1192`); `Stream.toList()` en `SubcategoriaService` (`java:S6204`).
- [x] **Tests:** limpieza de imports/variables sin uso y aserciones modernizadas (`ImagenStorageServiceTest`, `AccesorioRepositoryTest`, `CelularRepositoryTest`, `SecurityDataIntegrityIntegrationTest`, `MercadoPagoWebhookControllerTest`, `VentaServiceTest`); extracción de invocaciones fuera de lambdas en `assertThatThrownBy` (`java:S5778` en tests de Subcategoría, Venta y SDK MP); aserción añadida en `SdkMercadoPagoSignatureValidatorTest` (`java:S2699`).
- [x] **Frontend JS:** cadenas opcionales (`javascript:S6582`) en `app.js` y `modal_pago.js` (27/28 casos; se omitió 1 por posible cambio `null`→`undefined` en payload); `\d` (`S6353`), `password || null` (`S6644`), `else if` (`S6660`), comparación directa con `undefined` (`S7741`), `METODOS_MERCADO_PAGO_ONLINE` como `Set` (`S7776`, stub de test actualizado); en `modal_pago.js` eliminadas variables iniciales muertas (`S1854`/`S4165`) y ternario anidado extraído (`S3358`). Sin cambios de comportamiento.
- [x] **Sin tocar:** auth-restore UI, carrito localStorage/sessionStorage, panel admin, stock atómico, pagos/webhooks, `EnvironmentGuard`, encoding/JDK/env, Docker ni aislamiento H2/test. No hubo cambios de assets CSS; `index.html` sin cambios.
- [x] **Verificación:** `node --check` OK; `node --test src/test/js/*.test.js` → **88 pass**; `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors**.
- [ ] **Restantes (reportados para Accept/False Positive):** `java:S1135` (7 TODO son la palabra española "todo/TODO" en comentarios, falsos positivos); `java:S1452` (wildcards en `ResponseEntity<?>`/ResponseViews, cambio de contrato API); `java:S3776` y `javascript:S3776` (complejidad en auth/ventas/admin, refactor riesgoso); `java:S6809`, `javascript:S1479`, `javascript:S1874` (`document.write`), `javascript:S3735` (`void` intencional para promesas fire-and-forget), `javascript:S7785`, ternarios/constantes CSS (contraste, motion, selectores duplicados), `Web:S6819`/`Web:S7927` (diálogos/aria-label), `java:S5961` (test RBAC exhaustivo). `S6582` restante en `subcategoriaId` se dejó por semántica `null`/`undefined`.

## Actualización Anterior: Fix de SonarCloud Reliability (2 selects de filtros sin label)

- [x] **HTML (`index.html` L244/L253):** añadidos `<label for="filterEstado">` ("Filtrar por estado") y `<label for="filterSort">` ("Ordenar productos") visualmente ocultos con estilo inline `position:absolute;width:1px;height:1px;overflow:hidden;clip:rect(0 0 0 0);white-space:nowrap;` y `aria-label` equivalente en ambos `<select>`. Sin cambios de layout, IDs ni valores de opciones.
- [x] **Auditoría de controles:** resto de inputs/selects de `index.html` ya tienen label asociado, `aria-label` o checkbox envuelto en `<label>`; no se encontraron otros controles sin etiqueta.
- [x] **Sin cambios de assets:** no se modificó ningún `.js`/`.css`, cache-busting sin cambios.
- [x] **Tests:** JS `node --test src/test/js/*.test.js` → **88 pass**; `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test` (H2, perfil `test`) → **641 tests, 0 failures, 0 errors**.
- [x] **Sin tocar:** auth-restore, carrito localStorage/sessionStorage, panel admin, stock, pagos/webhooks, encoding/JDK/env, Docker ni aislamiento H2/test.

## Actualización Anterior: Fix de SonarCloud Reliability (114 issues de impacto RELIABILITY)

- [x] **JS (`app.js`, 12 issues `javascript:S7773`):** reemplazados `parseInt`/`parseFloat` por `Number.parseInt`/`Number.parseFloat`, `NaN` por `Number.NaN` e `isNaN` por `Number.isNaN`, preservando argumentos/radix y comportamiento.
- [x] **Java (`SubcategoriaController`, `java:S6813`):** inyección por campo con `@Autowired` reemplazada por inyección por constructor (`private final SubcategoriaService`) y eliminado el import de `Autowired`.
- [x] **HTML (`index.html`, 101 issues):** asociados los 47 `<label>` con su control mediante `for`/`id` (`Web:S6853`), añadido `aria-label` a los 4 controles sin etiqueta visible (`Web:InputWithoutLabelCheck`) y cambiado `autocomplete="street-address"` por `address-line1` en los 3 inputs de dirección (`Web:S6840`). Sin cambios de comportamiento ni estilos; cache-busting de `app.js` a `?v=20261226-sonar-reliability`.
- [x] **Tests:** actualizado `csp-static.test.js` para esperar `autocomplete="address-line1"` en los campos de dirección. Suite JS: **88 pass**. `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test` (H2, perfil `test`) → **641 tests, 0 failures, 0 errors**.
- [x] **Sin tocar:** auth-restore UI, carrito localStorage/sessionStorage, panel admin, stock crítico, encodings/JDK/env, Docker ni aislamiento H2/test.

## Actualización Anterior: Fix de SonarCloud DOM XSS en Filtros de Subcategorías (`app.js`)

- [x] **DOM XSS `jssecurity:S5696` (`renderizarFiltrosSubcategorias`):** reemplazado `container.innerHTML` dinámico por construcción DOM segura (`replaceChildren()`, `document.createElement('span'/'button')`, `textContent`, `className`, `dataset.subcategoria` y `style`), conservando etiqueta, botones, estado activo y lógica de `tipoFiltro` (`CELULAR`/`ACCESORIO`) y `categoriaActiva`. Se mantiene la delegación de click existente con `addEventListener`.
- [x] **Tabla admin de subcategorías (`renderizarTablaSubcategoriasAdmin`):** también se reemplazó la construcción dinámica de filas (`tbody.innerHTML = filas`) por nodos DOM seguros con los mismos datos, estilos, badges y botones `data-action`; los `innerHTML` restantes de carga/estado vacío/error en ese bloque son estáticos y se conservaron.
- [x] **Resto de `innerHTML` en `app.js`:** revisados; los demás usos dinámicos fuera de subcategorías siguen escapando datos con `escapeHtml` y no fueron alterados para evitar regresiones fuera del alcance.
- [x] **Tests:** ampliado `src/test/js/subcategoria-select.test.js` con un caso que verifica render DOM seguro de filtros, ausencia de `innerHTML`, etiqueta, botones, `data-subcategoria`, estado activo, delegación de click, filtrado por tipo y limpieza con categoría `todos`. Suite JS: **88 pass**.
- [x] **Cache-busting:** `index.html` actualiza `app.js?v=20261226-sonar-xss-filtros`.
- [x] **Verificación:** `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test -Dspring.profiles.active=test` (H2) → **641 tests, 0 failures, 0 errors, BUILD SUCCESS**; `node --check app.js` OK; `node --test src/test/js/*.test.js` → **88 pass**. Sin tocar auth-restore, carrito localStorage/sessionStorage, panel admin funcional, encoding/JDK/env, Docker ni aislamiento H2/test.

## Actualización Anterior: Fix de SonarCloud Quality Gate en `app.js` (XSS DOM, Math.random, promesas sin manejar)

- [x] **DOM XSS `jssecurity:S5696` (`poblarSelectSubcategoriasForm`):** reemplazado `select.innerHTML` por construcción DOM segura (`select.replaceChildren()`, `document.createElement('option')`, `value`/`textContent` y `appendChild`), conservando opción vacía y opciones filtradas por tipo con los mismos valores/textos. Sin `innerHTML` con datos dinámicos en ese bloque.
- [x] **Math.random (`generarClaveIdempotencia`):** ya no usa `Math.random()`. Mantiene `crypto.randomUUID()` y usa `crypto.getRandomValues()` como fallback seguro; último recurso sin Web Crypto usa marca temporal + contador (sin aleatoriedad insegura).
- [x] **Promesas sin manejar:** llamadas fire-and-forget a funciones `async` marcadas explícitamente con `void` (incluidas `sincronizarEstadoVipCliente`, `abrirModalMiPerfil`, `cerrarSesion`, `toggleAdminModal`, cargas admin y handlers delegados), preservando orden y semántica async existentes.
- [x] **Frontend:** cache-busting de `app.js` en `index.html` a `?v=20261226-sonar-fixes`. Sin tocar auth-restore, carrito localStorage/sessionStorage, panel admin, encoding/JDK/env, Docker ni aislamiento H2/test.
- [x] **Tests:** nuevo `src/test/js/subcategoria-select.test.js` (DOM seguro/opciones exactas + clave idempotencia con Web Crypto sin `Math.random`). Suite JS: **87 pass**. `mvn clean compile` → BUILD SUCCESS; `mvn test` (H2, perfil `test`) → **641 tests, 0 failures, 0 errors, BUILD SUCCESS**.

## Última Actualización: Fix de Stock Crítico de Accesorios en Panel/Catálogo (auth en catálogo + predicado compartido)

- [x] **Causa raíz:** `cargarProductos()` pedía `/api/celulares` y `/api/accesorios` sin `Authorization`, así que el staff recibía el DTO público (sin `stockMinimo`/`activo`) y el panel/filtro de stock crítico no podía clasificar correctamente los accesorios (ej. accesorio real `id 29` "Templado G60s", `stock=3 <= stock_minimo=5`, `activo=true` en `sintaxisdb_dev`, verificado por SELECT read-only). Además el filtro/filtro admin comparaban `stock <= stockMinimo` y el filtro público usaba `|| 0`, marcando falsos positivos cuando faltaba `stockMinimo`.
- [x] **Frontend (`app.js`):** `cargarProductos()` envía `Authorization: Bearer <token>` desde `sessionStorage` solo cuando hay sesión (sin token mantiene la proyección pública sin header). Se refresca el catálogo tras login de `ADMIN`/`EMPLEADO`, al abrir el Panel Admin (tras verificar rol) y tras logout manual/inactividad (ya sin token). Cache-busting de `app.js` a `?v=20261226-stock-critico-auth`.
- [x] **Predicado compartido `esStockCritico(p)`:** usado por badge de tarjeta, badge de detalle, filtro `stock-bajo` del catálogo, contador crítico admin, pestaña `stock-critico` y badge de la tabla admin; devuelve `false` si `stockMinimo` falta (`undefined`/`null`/`''`) o no es numérico.
- [x] **Tests:** nuevo `ProductDtoExposureIntegrationTest.accesorioCriticoActivoExponeStockMinimoAlStaffYApareceEnStockBajo` (H2 real: público sin `stockMinimo`/`activo`, ADMIN sí lo recibe en detalle y listado, y aparece en `/api/accesorios/stock-bajo`). Nuevo `src/test/js/stock-critical.test.js` (8 casos: predicado, badge, filtro, header Authorization presente/ausente, refresh en login staff/panel/logout). Suite JS: **85 pass**.
- [x] **Verificación:** `mvn clean compile` → BUILD SUCCESS; `mvn test` (H2, perfil `test`) → **641 tests, 0 failures, 0 errors, BUILD SUCCESS**; `node --test src/test/js/*.test.js` → **85 pass**. Sin tocar auth-restore UI, carrito localStorage/sessionStorage, encoding/JDK/env, ni aislamiento H2/test. Sin secretos en el diff.

## Última Actualización: Pre-Docker Security Hardening — Tanda 3 (ownership/RBAC, proyección pública de productos, defensa en profundidad)

- [x] **Ownership/RBAC en actualización de usuario:** en el API real el endpoint es `PUT/PATCH /api/auth/usuarios/{id}`. `SecurityConfig` ahora exige autenticación para `PUT/PATCH /api/auth/usuarios/*` (resto de `/api/auth/usuarios/**` sigue ADMIN). `AuthService.actualizarUsuario` valida propiedad en servicio: un usuario no staff solo puede editar su propio `idUsuario` (403 si intenta otro, sin filtrar existencia); ADMIN/EMPLEADO pueden editar cualquiera; solo ADMIN puede cambiar `rol` o `activo` (403 para intentos de escalada/desactivación). Se añadió alias `PATCH` en `AuthController` y tests de integración reales H2/JWT/BCrypt en `OwnershipSecurityIntegrationTest` (CLIENTE A vs B 403, self 200, escalada 403, EMPLEADO edita sin cambiar rol/estado, ADMIN edita todo).
- [x] **Proyección pública de productos (sin campos internos):** nuevos DTOs públicos `CelularPublicDTO`, `AccesorioPublicDTO` y `ProductoPublicDTO` (sin `stockMinimo` ni `activo`); `ResponseViews` elige DTO público para anónimos/CLIENTE y DTO completo para ADMIN/EMPLEADO. `CelularController`/`AccesorioController` aplican la proyección a todos los GET, listados, filtros, búsquedas y respuestas mutantes. Los endpoints `GET /api/celulares/stock-bajo` y `/api/accesorios/stock-bajo` quedan restringidos a ADMIN/EMPLEADO en `SecurityConfig` y `@PreAuthorize`. Test `ProductDtoExposureIntegrationTest` (H2 real) verifica ausencia de `stockMinimo`/`activo` para público y CLIENTE, presencia para ADMIN y 401/403/200 en stock-bajo.
- [x] **Defensa en profundidad en servicios:** `VentaService` valida/normaliza `metodoPago` contra whitelist (incluye alias QR y `TARJETA_CREDITO/DEBITO`) y rechaza descuentos no finitos antes de tocar stock (también en `actualizar`); `CelularService`/`AccesorioService` validan precio finito, stock/stockMínimo no negativos y dimensiones de celular en `guardar` y `actualizar`, y evitan overflow en `reponerStock`; `ClienteService` valida puntos positivos en `restarPuntos`, configuración de puntos positiva/ finita y ownership de ficha (`validarOwnershipCliente`) como defensa adicional (el endpoint `/api/clientes/{id}` sigue siendo solo ADMIN). Tests unitarios nuevos en `CelularServiceTest`, `AccesorioServiceTest`, `ClienteServiceTest`, `VentaServiceTest`.
- [x] **Stock atómico/concurrencia:** ya implementado en tandas previas (`VentaService` con `@Transactional`, `findByIdForUpdate` en orden de ID y `reducirStockAtomico` condicional `stock >= cantidad AND activo = true`); el test enfocado existente `VentaStockConcurrencyIntegrationTest` (dos clientes por la última unidad → una sola venta, stock 0) se mantiene pasando.
- [x] **Sin tocar:** CSP/headers, encoding/JDK/env, auth-restore UI, carrito localStorage/sessionStorage, guard H2/aislamiento tests, pagos/webhooks y lógica de negocio no relacionada.
- [x] **Verificación:** `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test` (H2, perfil test) → **640 tests, 0 failures, 0 errors, BUILD SUCCESS** (antes 632); `node --test src/test/js/*.test.js` → **77 pass**.

## Última Actualización: Pre-Docker Security Hardening — Tanda 2 (patch updates de dependencias)

- [x] **Actualizaciones aplicadas en `pom.xml` (misma línea major/minor, Java 17):** Spring Boot `3.4.5 → 3.4.13`; Spring Framework `6.2.8 → 6.2.19`; Spring Security `6.4.6 → 6.4.13`; PostgreSQL JDBC `42.7.5 → 42.7.15` (CVE-2026-134841 / CVE-2026-134842); Logback `1.5.20 → 1.5.38`; Tomcat `10.1.44 → 10.1.63`; Jackson `2.18.6 → 2.18.13`; JJWT (`api`/`impl`/`jackson`) `0.12.6 → 0.12.7`. Se conservan los overrides explícitos de parches más recientes que el BOM de Boot 3.4.13.
- [x] **Sin cambio:** MercadoPago SDK `3.7.0` (no existe versión posterior); sin saltos de major/minor.
- [x] **Sin tocar:** auth-restore UI, carrito localStorage/sessionStorage, aislamiento H2/guard, lógica de negocio, configuración de perfiles/secretos.
- [x] **Verificación:** `./mvnw clean compile` → BUILD SUCCESS; `./mvnw clean test` (H2, perfil test) → **632 tests, 0 failures, 0 errors**; `node --test src/test/js/*.test.js` → **77 pass**; sin secretos committeados.

## Última Actualización: Pre-Docker Security Hardening — Tanda 1 (config, secretos, perfiles)

- [x] **DevTools deshabilitado en `docker` y `prod`:** `spring.devtools.restart.enabled=false` agregado en `application-docker.yml`, `application-prod.yml`, `application-docker-example.yml` y el nuevo `application-prod-example.yml`. `spring-boot-devtools` quedó en `pom.xml` (runtime/optional, sin cambios): Spring Boot lo excluye automáticamente del JAR repackageado que usa Docker/producción; no requiere exclusión adicional en el pom.
- [x] **Secretos por variables de entorno:** `application.yml` mantiene placeholders `${JWT_SECRET}`, `${DB_USER}`, `${DB_PASSWORD}`, `${ADMIN_EMAIL}`, `${ADMIN_PASSWORD}`, `${MP_ACCESS_TOKEN}`, `${MP_PUBLIC_KEY}`, `${MP_WEBHOOK_SECRET}`, `${MP_NOTIFICATION_URL}`, `${FRONTEND_BASE_URL}`; `prod` usa `${DB_HOST}/${DB_PORT}/${DB_NAME}/${DB_SSLMODE}`. Existen `application-dev-example.yml`, `application-docker-example.yml`, `application-prod-example.yml` y `.env.example`; `.gitignore` excluye `.env`, `.env.*`, `.env.test`, `*.env.*` (permitiendo `!.env.example`). `.env` no está trackeado.
- [x] **JPA/SQL:** valores actuales ya correctos — `ddl-auto`: `update` en `dev`, `validate` en `docker`/`prod`; `spring.sql.init.mode: never` en `dev`/`docker`/`prod`. Se agregó `spring.jpa.open-in-view: false` en `docker`/`prod` (y examples); en `dev` queda el default (true) para no arriesgar regresiones de lazy loading.
- [x] **Logging:** `docker` y `prod` fijan `logging.level.root: INFO` y `com.adrian.sintaxis: INFO` (security INFO), `show-sql: false`; sin DEBUG ni logs de tokens/contraseñas. `dev` conserva DEBUG en la app.
- [x] **EnvironmentGuard intacto** (sin cambios). `auth-restore`, carrito localStorage/sessionStorage, aislamiento H2 y lógica de negocio sin tocar.
- [x] **Verificación:** `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test` (H2, perfil test) → **632 tests, 0 failures, 0 errors**; app iniciada localmente con perfil `dev` → EnvironmentGuard OK (`host 'localhost'`, fuera de Docker), Hikari conectado a PostgreSQL local, `Started SintaxisApplication`, `GET /` → HTTP 200. Sin secretos committeados.

## Última Actualización: Eliminación de Subcategoría con 409 (sin 500) y Verificación del Header nosniff

- [x] **Subcategoría en uso → 409 (antes podía 500/desvincular):** `SubcategoriaService.eliminar` ya no desvincula silenciosamente los productos; ahora cuenta los celulares y accesorios asociados (`countBySubcategoriaIdSubcategoria`, sin filtro de `activo` para respetar la FK física) y, si hay alguno, lanza la nueva `SubcategoriaEnUsoException` (`@ResponseStatus(CONFLICT)`), manejada en `ProductoExceptionHandler` → **409** con mensaje genérico `"No se puede eliminar la subcategoría porque tiene productos asociados."` (sin stacktrace ni detalles internos). Solo se elimina (204) cuando no tiene productos. El `@Operation` de Swagger del `DELETE /api/subcategorias/{id}` quedó actualizado.
- [x] **Frontend alineado (`app.js`):** el modal de eliminación ahora advierte `"No se puede eliminar: tiene N asociado(s). Reasigne o elimine esos productos primero"` y deshabilita el botón de confirmación ("Reasignar productos primero") cuando hay productos; el handler de error ya mostraba el mensaje del backend. Cache-busting de `app.js` a `?v=20261223-subcategoria-409`.
- [x] **Header `X-Content-Type-Options: nosniff` (hallazgo = falso positivo):** verificado con curl sobre el app en vivo (dev) que ya está presente en 401 (sin token), 403 (rol sin permiso), 204 (forgot-password y DELETE) y en 200/400/404/405/OPTIONS; lo emite por defecto el `HeaderWriterFilter` de Spring Security (el `.headers(...)` solo añade CSP sin quitar los headers por defecto). No se modificó `SecurityConfig`; se añadieron 3 tests de regresión en `SecurityConfigTest` (`shouldSendNosniffOnUnauthorized/Forbidden/NoContent`) que fijan el header en 401/403/204.
- [x] **Tests nuevos/actualizados:** `SubcategoriaServiceTest` (3 casos reescritos: accesorios→conflicto, celulares→conflicto, sin productos→elimina), `SubcategoriaServiceIntegrationTest` (H2 real: con accesorio/celular→conflicto sin borrar ni desvincular, sin productos→borra) y nuevo `SubcategoriaDeleteIntegrationTest` (HTTP real: 409 con producto + mensaje genérico, 204 sin productos y borrado). 6 tests netos nuevos.
- [x] **Rate limit en `reset-password` (opcional):** NO agregado. Requiere tocar la infraestructura de Bucket4j (`AuthRateLimitService` + config + tests) y queda fuera del alcance de los dos hallazgos; `reset-password` ya tiene protección por token (`MAX_RESET_ATTEMPTS = 5`) y expiración de 10 minutos. Se reporta y se omite.
- [x] **Sin tocar:** auth-restore UI fix, carrito localStorage/sessionStorage, login genérico, stock atómico, pagos/webhooks, `EnvironmentGuard` ni aislamiento H2/test. Dev DB restaurada al baseline (producto=13, subcategorias=10, usuario=6, cliente=3) tras limpiar los datos de prueba de la verificación.
- [x] **Verificación:** `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test` (perfil `test`, H2) → **632 tests, 0 failures, 0 errors, BUILD SUCCESS** (antes 626); `node --test src/test/js/*.test.js` → **77 pass**. Sin secretos committeados.

## Última Actualización: Hardening del Flujo de Reset de Contraseña (token fuerte 64-hex, sin logs, 400 genérico)

- [x] **Token fuerte:** el reset dejó de usar OTP de 6 dígitos. `AuthService.forgotPassword` genera ahora 32 bytes de `SecureRandom` codificados a 64 caracteres hexadecimales (`HexFormat`), guardados como hash SHA-256 + Base64 (44 caracteres). Se conserva la expiración de 10 minutos y `MAX_RESET_ATTEMPTS = 5`.
- [x] **Sin logs del código en claro:** eliminado el log `🔑 [RECUPERACIÓN...]` y la flag `app.security.reset-code-logging` (junto con su `@Value` y el campo `resetCodeLoggingEnabled`). Se quitaron las referencias en `application-prod.yml`, `application-test.yml`, `.env.example`, `.env` y `README-env.md`. El token en claro ya no puede filtrarse por logs en ningún entorno.
- [x] **400 genérico en `reset-password`:** nueva excepción `ResetTokenInvalidoException` (`@ResponseStatus(BAD_REQUEST)`) manejada en `AuthExceptionHandler` → 400 con el mensaje único `"Código de recuperación inválido o expirado"`. Todos los fallos (email inexistente, sin token, expirado, bloqueado o incorrecto) devuelven el mismo 400, sin filtrar si la cuenta existe. `TokenInvalidoException` (JWT) sigue en 401 intacto.
- [x] **DTO y frontend alineados a 64-hex:** `ResetPasswordDTO.token` ahora exige `@Size(min=64,max=64)` + `@Pattern("^[0-9a-fA-F]{64}$")`. En `index.html` el input `#resetTokenInput` pasa a `maxlength="64"`, se quita `inputmode="numeric"` y se actualizan el label, placeholder y textos de ayuda (ya no mencionan "6 dígitos" ni "logs"). `app.js` actualiza el mensaje de éxito de forgot-password.
- [x] **`forgot-password` en 204 uniforme** (sin body) tanto para email existente como inexistente, verificado por test.
- [x] **Tests (`AuthSecurityIntegrationTest`, H2 real):** los tests de reset ya no extraen el OTP del log; usan `hashToken` (réplica SHA-256+Base64) + `asignarTokenReset` para fijar un token conocido. Nuevos casos: `forgotPassword_returns204UniformlyAndStoresTokenAsHash`, `resetPassword_expiredToken_returns400Generic` y `resetPassword_malformedToken_returns400Generic`; actualizados los existentes a 400 (`resetCode_isStoredHashedAndBlockedAfterFiveWrongAttempts`, `resetWithValidCode_changesPasswordAndRevokesSessions`, `resetPassword_doesNotRevealWhetherEmailExists`, `resetPassword_rejectsWeakPassword`). `ValidPasswordValidatorTest` usa un token de 64-hex válido.
- [x] **Sin tocar:** auth-restore UI fix, carrito localStorage, login genérico, stock atómico, pagos/webhooks, `EnvironmentGuard` ni aislamiento H2/test.
- [x] **Verificación:** `./mvnw clean compile` → BUILD SUCCESS; `./mvnw test` (perfil `test`, H2) → **626 tests, 0 failures, 0 errors, BUILD SUCCESS** (antes 623); `node --test src/test/js/*.test.js` → **77 pass**; `node --check app.js` OK. Sin secretos committeados.

## Última Actualización: Cierre de Enumeración en Reset y Política de Contraseña Fuerte

- [x] **Enumeración de cuentas en `reset-password` corregida:** `AuthService.resetPassword` devolvía mensajes distintos según el fallo (`"ha expirado"`, `"bloqueado por demasiados intentos"` vs `"inválido o expirado"`), lo que permitía distinguir emails registrados (forgot-password → 5 intentos fallidos → observar el mensaje). Ahora todos los fallos (email inexistente, sin código, expirado, bloqueado o incorrecto) lanzan el mismo `TokenInvalidoException(CODIGO_RECUPERACION_INVALIDO = "Código de recuperación inválido o expirado")`. Se preserva el bloqueo por fuerza bruta (5 intentos) y la limpieza del código expirado; solo cambia el mensaje.
- [x] **Política de contraseña fuerte (cambio y reset):** nuevo constraint Bean Validation `@ValidPassword` + `ValidPasswordValidator` (paquete `com.adrian.sintaxis.validation`) que exige mínimo 8 caracteres con al menos una mayúscula, una minúscula y un número. Aplicado a `CambiarPasswordDTO.passwordNueva` y `ResetPasswordDTO.passwordNueva` (reemplaza el `@Size(min=6)` previo que aceptaba `abcdef`). Los DTO siguen con `@NotBlank`; el validador devuelve `true` para `null` para no duplicar el error de `@NotBlank`.
- [x] **Frontend alineado:** `app.js` agrega `validarContrasenaSegura()` y lo usa en `ejecutarCambiarPassword` y `ejecutarResetPassword`; `minlength` y placeholders de los campos de nueva contraseña pasan de 6 a 8 caracteres con la descripción de complejidad (`index.html` y formulario de perfil en `app.js`).
- [x] **Tests:** nuevo `ValidPasswordValidatorTest` (6 casos con validador real, sin mocks) y 3 casos de integración real en `AuthSecurityIntegrationTest`: `resetPassword_doesNotRevealWhetherEmailExists` (email inexistente == código incorrecto == bloqueo, mismo mensaje), `cambiarPassword_rejectsWeakPasswords` (sin complejidad / corto → 400, válida → 204) y `resetPassword_rejectsWeakPassword` (débil → 400).
- [x] **Sin tocar:** auth-restore, carrito localStorage, login genérico (`Credenciales inválidas`), stock atómico, pagos/webhooks, `EnvironmentGuard`, ni el flujo de registro (sigue con `@Size(min=6)` en `RegisterRequestDTO`, fuera del alcance de la auditoría).
- [x] **Limpieza:** eliminado el usuario de prueba de la auditoría previa (`usuario=24`, `cliente=402`, email `audit.pwdreset.*@sintaxis.test`) en `sintaxisdb_dev` (FK-safe, sin ventas/detalles asociados).
- [x] **Verificación:** `./mvnw test` (perfil `test`, H2) → **623 tests, 0 failures, 0 errors, BUILD SUCCESS** (antes 613); `node --test src/test/js/*.test.js` → **77 pass**; `node --check app.js` OK. Sin secretos committeados.

## Última Actualización: Hardening de Mercado Pago Sandbox (fail-fast de producción + test de integración del webhook)

- [x] **Fail-fast de producción:** `ProductionSafetyValidator` (`@Profile("prod")`) ahora aborta el arranque si `MP_SIMULATION_ENABLED=true` **o** si faltan `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET` o `MP_NOTIFICATION_URL` (antes solo bloqueaba la simulación). En `dev`/`docker`/`test` el bean no se registra, por lo que la app arranca sin credenciales conservando el fail-closed en runtime (el gateway lanza al faltar token y el webhook responde 401 al faltar secreto).
- [x] **Test de integración del webhook (`MercadoPagoWebhookIntegrationTest`, H2 perfil `test`, sin red):** cablea `MercadoPagoWebhookController` + `MercadoPagoWebhookService` + `SdkMercadoPagoSignatureValidator` real (secreto de test vía `@DynamicPropertySource`, derivado de env con fallback) + H2, mockeando solo `MercadoPagoGateway`; calcula firmas HMAC-SHA256 reales en el test. 7 casos: `approved` → Pagada + puntos (200) una vez + stock reservado una vez; `pending` → Pendiente sin puntos; duplicado `(data.id, type)` → ignorado sin doble efecto; firma inválida/ausente → 401 sin efectos ni evento guardado; estado del body ignorado (se usa el estado devuelto por la API); duplicado concurrente → efecto único.
- [x] **Test del validador (`ProductionSafetyValidatorTest`):** 6 casos — simulación en prod, falta de token/secreto/URL, prod completo OK, y gateo a `@Profile("prod")` (dev/docker/test no se ven afectados).
- [x] **Docs:** `AGENTS.md`, `docs/constitution.md`, `application-{dev,docker}-example.yml`, `.env.example` y `README-env.md` documentan el fail-fast de prod, la regla sandbox (`TEST-...`) vs prod (`APP_USR-...`), "tests sin credenciales" y "cómo probar el webhook localmente", junto con la nota de seguridad (nunca loguear secretos / nunca confiar en el body / siempre consultar el estado server-side).
- [x] **Sin tocar:** auth-restore, carrito localStorage, Idempotency-Key, lock de concurrencia de stock, aislamiento H2, encoding/JDK/env, ni el flujo webhook existente (fail-closed, dedup y máquina de estados intactos). Opción 1 del plan: sin endpoint dev-only ni cambios de controlador.
- [x] **Verificación:** `./mvnw test` (perfil `test`, H2) → **613 tests, 0 failures, 0 errors, BUILD SUCCESS** (antes 598); `node --test src/test/js/*.test.js` → **77 pass**. Sin secretos committeados (solo placeholders y el fallback de test resuelto por `System.getenv().getOrDefault("MP_WEBHOOK_SECRET", ...)`).

## Última Actualización: Idempotencia de Checkout (anti doble-envío backend + frontend)

- [x] **Causa raíz:** dos POST paralelos a `/api/ventas` del mismo CLIENTE con el mismo carrito creaban dos ventas y decrementaban stock dos veces. No había `Idempotency-Key` ni restricción única ni guarda de venta pendiente.
- [x] **Backend:** `Venta` ahora tiene `idempotencyKey` (`@Column(unique = true)`, nullable). El checkout `POST /api/ventas` acepta el header `Idempotency-Key` (o el campo `requestId` del DTO). `VentaService.guardarConIdempotencia` devuelve la venta ya creada en un reintento (`replay=true` → HTTP 200) o crea una nueva (`201`). Una carrera concurrente pierde contra la restricción única: `saveAndFlush` lanza `DataIntegrityViolationException` → `VentaIdempotenciaConflictException` (409), y la transacción revierte también el decremento atómico de stock. `VentaCreacionResult` permite al controlador responder 200 vs 201.
- [x] **Frontend (`app.js`):** `procesarCompraConMetodo` genera/reutiliza una `Idempotency-Key` por intento (derivada de la huella del carrito+método, reutilizada en reintentos, regenerada si cambia el carrito), la envía en el header, mantiene el botón deshabilitado en vuelo y maneja el `409` informando al usuario sin duplicar ni vaciar el carrito. Cache-busting de `app.js` a `?v=20261219-checkout-idempotency`.
- [x] **Tests:** nuevo `VentaIdempotenciaIntegrationTest` (H2, perfil `test`, sin transacción de test): reintento secuencial con la misma clave → 200 y misma venta, stock decrementado una vez; dos peticiones paralelas con la misma clave → 1 venta, stock -1. `checkout-flow.test.js` cubre header presente, reutilización de clave entre reintentos, manejo de 409 y regeneración al cambiar el carrito (4 casos nuevos).
- [x] **Limpieza de residuo en `sintaxisdb_dev`:** eliminados FK-safe `detalle_venta` (29,30) → `venta` (22,23) → `usuario` (15) → `cliente` (152) y restaurado stock +2 del producto 14 (48 → 50).
- [x] **Verificación:** `./mvnw test` (perfil `test`, H2) → **598 tests, 0 failures, 0 errors, BUILD SUCCESS**; `node --test src/test/js/*.test.js` → **77 pass**; `node --check app.js` OK. Sin cambios en auth-restore, carrito localStorage, encoding/JDK/env ni aislamiento H2.

## Última Actualización: Auditoría de Seguridad del Rol CLIENTE (HTTP real en dev + tests H2)

- [x] **Hallazgos corregidos:**
  - **Overflow de cantidades duplicadas (`VentaService.consolidarCantidades`):** la suma con `Integer::sum` podía desbordar a negativo y evadir `stock >= cantidad`, inflando stock. Ahora acumula en `long`, rechaza totales `> Integer.MAX_VALUE` o `<= 0` con `CantidadInvalidaException` (400) y `ProductoRepository.reducirStockAtomico` exige `:cantidad > 0` como defensa en profundidad.
  - **Errores de validación/JSON devolvían 401 en HTTP real:** las excepciones MVC (`MethodArgumentNotValidException`, `HttpMessageNotReadableException`, etc.) caían al dispatch interno `/error`, que en la cadena stateless respondía 401 (el frontend lo interpretaba como sesión expirada). Nuevo `ApiExceptionHandler` devuelve 400 JSON y `SecurityConfig` permite el dispatch `DispatcherType.ERROR`.
  - **`VentaNoEncontradaException` sin mapeo:** `VentaExceptionHandler` ahora responde 404 JSON (usado por `/api/pagos/crear-preferencia`).
  - **401 vs 403:** sin token ahora es 401 `Unauthorized` (entry point JSON) y usuario autenticado sin permisos sigue siendo 403; tests actualizados.
- [x] **Tests nuevos (`ClienteRoleSecurityIntegrationTest`, H2 aislado):** 11 casos HTTP reales con JWT emitido por login/register: precio/estado/descuento forjados, cantidad > stock, cantidad == stock, `idCliente` spoofeado, rollback atómico de stock, overflow de líneas duplicadas, validación 400/404, 401 sin token/expirado/logout/deshabilitado, matriz RBAC 403, ownership de ventas/pagos y `VentaNoEncontrada` 404. Ajustado `@Transactional(NOT_SUPPORTED)` para observar el rollback real.
- [x] **Verificación HTTP en vivo (`http://localhost:8080`, perfil dev):** todos los controles PASS (zero-trust checkout, stock atómico/rollback, validación sin 500, 401/403/RBAC, ownership, logout, usuario desactivado, rate limit forgot-password 3x204→429 y login→429 con `Retry-After`). Datos de prueba eliminados; `sintaxisdb_dev` quedó en el baseline (`usuario=6`, `cliente=3`, `producto=13`, `venta=11`, `detalle_venta=16`), sin stock negativo, totales negativos ni ventas huérfanas.
- [x] **Suite completa:** `./mvnw test` (perfil `test`, H2) → **596 tests, 0 failures, 0 errors, Skipped: 0, BUILD SUCCESS**. Sin cambios en auth-restore, carrito, encoding/JDK/env.

## Última Actualización: Aislamiento Forzado de Tests contra PostgreSQL de Dev

- [x] **Configuración test verificada:** `src/test/resources/application-test.yml` usa H2 en memoria (`jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`), dialecto `H2Dialect`, `ddl-auto=create-drop`; se agregó `spring.sql.init.mode: never` para impedir `data.sql`/`import.sql`.
- [x] **Guard global nuevo (`TestDatabaseGuardInitializer`):** registrado en `src/test/resources/META-INF/spring.factories`; en todo contexto Spring de test aborta el arranque si `spring.datasource.url` no empieza con `jdbc:h2:`. Bloquea explícitamente `jdbc:postgresql://localhost:5432/sintaxisdb_dev`.
- [x] **Auditoría de perfiles:** los 59 contextos Spring de test declaran `@ActiveProfiles` con `test`; solo `SimulatedPaymentFlowIntegrationTest` usa `{"test","dev"}` y ya sobreescribe la URL a H2 (ahora también validado por el guard). Surefire no define `spring.profiles.active`; `spring.profiles.default=dev` no aplica porque todos los tests fijan el perfil.
- [x] **Tests de regresión:** `TestDatabaseIsolationTest` ahora valida `spring.sql.init.mode=never` y que el guard global realmente se ejecutó; nuevo `TestDatabaseGuardInitializerTest` (4 casos: H2 permitido, Postgres dev bloqueado, contexto sin datasource ignorado, prefijo H2).
- [x] **Historial git:** `git log -S stocktest` y `-G 'stocktest|Stock 101'` sin coincidencias; no se encontró origen del dato residual.
- [x] **Verificación:** `./mvnw test` → **585 tests, 0 failures, 0 errors, BUILD SUCCESS**; tras la suite, `sintaxisdb_dev` mantiene `usuario`/`cliente` con emails `%sintaxis.test%` en **0**. Sin cambios en auth-restore, carrito, encoding/JDK/env.

## Última Actualización: Refresco de Stock del Catálogo Tras Checkout Exitoso (sin Ctrl+F5)

- [x] **Causa raíz:** tras una compra offline (EFECTIVO/TRANSFERENCIA) el stock en la UI quedaba con el valor previo a la compra hasta un Ctrl+F5. El backend ya decrementa el stock correctamente al crear la venta (JPQL atómico); solo faltaba refrescar el catálogo en el frontend.
- [x] **`cargarProductos()` (`app.js`):** los `fetch('/api/celulares')` y `fetch('/api/accesorios')` ahora usan `{ cache: 'no-store' }` para evitar caché del navegador al refrescar.
- [x] **`procesarCompraConMetodo()` (`app.js`):** en el flujo offline, tras `vaciarCarrito()` y `mostrarConfirmacionCompra()`, se llama `await cargarProductos()` para re-renderizar el catálogo con el stock reservado sin recargar la página. El flujo online (Mercado Pago) redirige a la pasarela y recarga la página al volver, por lo que ya refresca el catálogo en el `DOMContentLoaded` inicial.
- [x] **Cache busting:** `index.html` actualizado a `app.js?v=20261218-refresh-stock`.
- [x] **Tests frontend:** `checkout-flow.test.js` agregó stub `cargarProductos` (contador `refrescosCatalogo`) y valida que el flujo offline refresca el catálogo (1 vez) y el online no (0 veces). `cart-session-isolation.test.js` sigue en verde sin cambios (el entorno completo define `cargarProductos`).
- [x] **Backend intacto:** no se modificó la lógica de decremento atómico de stock, ni auth-restore, ni la persistencia del carrito.
- [x] **Verificación:** `./mvnw test -Dspring.profiles.active=test` → **579 tests, 0 failures, 0 errors, BUILD SUCCESS** (H2); `node --test src/test/js/*.test.js` → **73 pass**; `node --check app.js` OK.

## Última Actualización: Eliminación de `spring.jackson.charset` Inválido y YAML Anidado en dev/docker

- [x] **Propiedad inválida eliminada:** se quitó `spring.jackson.charset: UTF-8` de `application-dev.yml` (no existe en Spring Boot 3.4.5; Jackson usa UTF-8 por defecto). Verificado con grep en todo `src/`: no queda en ningún `.yml`.
- [x] **YAML normalizado:** `application-dev.yml` y `application-docker.yml` pasaron a estructura YAML anidada preservando todas las claves/valores y comentarios; comparación aplanada contra la versión previa: 0 claves agregadas/cambiadas, solo se eliminó `spring.jackson.charset`. `application-dev-example.yml` ya estaba anidado y sin la propiedad inválida.
- [x] **Se conservan:** `spring.messages.encoding=UTF-8` y `server.servlet.encoding.*` en dev/docker. `spring.jackson.time-zone` (válida) permanece; claves custom (`admin.*`, `app.*`, `jwt.*`, `mercadopago.*`, `upload.path`, `ventas.pendientes.*`) son usadas por el código.
- [x] **Verificación:** `./mvnw clean test` → **578 tests, 0 failures, 0 errors, BUILD SUCCESS** (perfil `test`, H2), incluyendo `EnvironmentGuardTest` (11 tests OK). Sin cambios en auth-restore ni en la lógica del carrito.

## Última Actualización: Migración de Configuración a YAML y UTF-8 Explícito (sin problemas ISO-8859-1 en IntelliJ)

- [x] **Migración completa a YAML:** se convirtieron `application.properties`, `application-{dev,docker,prod}.properties`, `application-{dev,docker}-example.properties` y `src/test/resources/application-test.properties` a `application*.yml` (UTF-8 nativo de Spring Boot/IntelliJ), preservando todas las claves, valores y placeholders `${...}`. Se eliminaron los `.properties` antiguos para evitar la precedencia de `.properties` sobre `.yml`. No quedan `.properties` de configuración de la app en `src` (solo `.mvn/wrapper/maven-wrapper.properties`).
- [x] **UTF-8 explícito por perfil:** `application-dev.yml` y `application-docker.yml` incluyen `spring.messages.encoding=UTF-8` y `server.servlet.encoding.{charset=UTF-8,enabled=true,force=true}`. También se alinearon `application-prod.yml`, `application-dev-example.yml` y `application-docker-example.yml`.
- [x] **UTF-8 en build/JDK/IDE:** nuevo `.mvn/jvm.config` (`-Dfile.encoding=UTF-8`), `Dockerfile` (`java -Dfile.encoding=UTF-8 -jar app.jar`), `pom.xml` (Surefire pasa `file.encoding=UTF-8`, además del `project.build.sourceEncoding`/`maven.compiler.encoding` ya existentes) y `.editorconfig` (`charset=utf-8`, LF, también para `*.properties`).
- [x] **Tests de configuración:** los 4 tests que fijaban `@TestPropertySource(locations="classpath:application-test.properties")` ahora cargan `application-test.yml` automáticamente vía `@ActiveProfiles("test")`.
- [x] **Docs/guard sincronizados:** referencias `.properties` → `.yml` actualizadas en `EnvironmentGuard`, `docker-compose.yml`, `.env.example`, `.gitignore`, `AGENTS.md`, `docs/constitution.md`, `README-env.md` y `MEMORY.md`.
- [x] **Verificación:** comparación programática viejo `.properties` vs nuevo `.yml` (0 claves faltantes, 0 valores cambiados); sin BOM en ningún archivo; `./mvnw clean test` → **578 tests, 0 failures, 0 errors, BUILD SUCCESS** (perfil `test`, H2); `node --test src/test/js/*.test.js` → **73 pass**. Sin cambios en auth-restore ni en la lógica del carrito.

## Última Actualización: Ocultar Productos Borrados (activo=false) y Bloqueo de Doble Envío al Crear Producto

- [x] **Bug 1 (producto borrado visible):** los productos/accesorios con `activo=false` seguían apareciendo en el panel admin y en el catálogo público porque `listarTodos` usaba `findAllOrderedBySubcategoriaNombre` sin filtro de actividad. Se agregó `WHERE ... activo = true` (y su `countQuery`) en `CelularRepository` y `AccesorioRepository`, por lo que la API pública ya no expone productos borrados.
- [x] **Bug 2 (creación duplicada con un solo submit):** `guardarProductoAdmin` no tenía guarda de doble envío. Se añadió la guarda `guardarProductoAdmin.enCurso` (mismo patrón que `guardarClienteAdmin`/`guardarUsuarioAdmin`) con deshabilitado del botón `#btnSubmitForm` ("Guardando...") y restauración en `finally`.
- [x] **Tests backend:** nuevos casos `findAllOrderedBySubcategoriaNombre_ShouldExcludeInactive*` en `CelularRepositoryTest` y `AccesorioRepositoryTest` (verifican que los inactivos quedan excluidos y `allMatch(isActivo)`).
- [x] **Tests frontend:** nuevo `src/test/js/admin-product-form.test.js` (3 casos: alta única + recarga, botón deshabilitado/rehabilitado durante el envío, bloqueo de un segundo envío concurrente sin duplicados).
- [x] **Verificación:** `mvn test -Dspring.profiles.active=test` → **578 tests, 0 failures, 0 errors, BUILD SUCCESS** (H2); `node --test src/test/js/*.test.js` → **73 tests OK**; `node --check app.js` OK. Sin cambios en `.env` ni configuración.

## Última Actualización: Separación de Entornos (dev local vs docker) con Perfiles Explícitos

- [x] **Configuración por perfiles:** `application.yml` quedó como base común sin secretos (app name, jackson, JPA común, pool, CORS, JWT, Mercado Pago, uploads, rate-limiting, expiración de ventas). La conexión a BD y el `ddl-auto` se movieron a `application-dev.yml` (localhost:5432/`sintaxisdb_dev`, `ddl-auto=update`) y `application-docker.yml` (postgres:5432/`sintaxisdb_docker`, `ddl-auto=validate`). Ambos fijan el host (sin `${DB_HOST}`) para impedir crossover.
- [x] **`spring.sql.init.mode=never`** en dev y docker: ningún script reinserta Clientes borrados. No hay `data.sql`/`import.sql`/Flyway.
- [x] **Plantillas GitHub:** nuevos `application-dev-example.yml` y `application-docker-example.yml` con `CHANGE_ME`; se eliminó el obsoleto `application.yml.example`. Los archivos reales solo tienen placeholders `${...}` (sin secretos), por lo que se versionan; los secretos viven solo en `.env`.
- [x] **Guard de arranque:** nuevo `EnvironmentGuard` (`@Profile({"dev","docker"})`, `InitializingBean`) que falla el arranque si `dev` corre dentro de Docker, si `dev` apunta a `postgres`, si `docker` apunta a `localhost` (u otro host), o si `dev` y `docker` están activos a la vez. Detección de Docker por `/.dockerenv`, env `DOCKER`/`container`/`KUBERNETES_SERVICE_HOST` y cgroup.
- [x] **Tests:** nuevo `EnvironmentGuardTest` (9 casos: parseo de host, dev localhost OK, dev con postgres/arbitrario falla, docker postgres OK, docker localhost/arbitrario falla, dev+docker juntos falla).
- [x] **Entorno y compose:** `.env` quedó con `DB_HOST=localhost` (referencial; el host real lo fija cada perfil). `docker-compose.yml` pasó a `SPRING_PROFILES_ACTIVE=docker`, `POSTGRES_DB=sintaxisdb_docker` y se quitó el override `SPRING_JPA_HIBERNATE_DDL_AUTO` (lo gobierna el perfil). `.env.example` reescrito con la matriz de entornos.
- [x] **Docs:** `AGENTS.md` (nueva sección "Matriz de Entornos") y `docs/constitution.md` (sección 3.1) documentan la matriz dev/docker/prod, la regla de instancia única, `sql.init.mode=never` y JDK 17 + UTF-8.
- [x] **`pom.xml` UTF-8** ya presente en el árbol (`project.build.sourceEncoding`, `project.reporting.outputEncoding`, `maven.compiler.encoding` = UTF-8); se incluye en el commit de configuración.
- [x] **Sin tocar:** `restaurarEstadoAuthAlCargar`, `actualizarUILandingSesion`, guard de `toggleLoginModal`, lógica de carrito `sintaxis_carrito` y sin re-activar contenedores Docker.

## Última Actualización: Cobertura Automatizada de los 6 Checks Manuales Pendientes

- [x] **Check 1 (recarga con sesión válida):** cubierto por `auth-restore.test.js` (modal oculto, `esClienteAutenticado()` true, 2 items) y `cart-persistence.test.js` (recarga + 2 items + total 550). Sin cambios.
- [x] **Check 2 (modal de revisión):** nuevo `review-modal.test.js` (3 casos: confirm deshabilitado hasta marcar el checkbox, "Volver y editar" cierra sin modificar `sintaxis_carrito` ni ir al pago, descuento VIP y total en negrita). La nota `#cartAuditNotice` con el total se cubre en `cart-persistence.test.js`. El ruteo `finalizarCompra → mostrarRevisionCompra` y el contenido ya estaban en `checkout-review.test.js`.
- [x] **Check 3 (recálculo del total en backend):** ya cubierto por `VentaCheckoutFlowIntegrationTest.clienteAutenticadoPuedeComprarConElPayloadExacto...` y `VentaServiceTest.guardar_ShouldPersistDetalleConPrecioServidorYSubtotal`.
- [x] **Check 4 (total manipulado):** nuevo `VentaCheckoutFlowIntegrationTest.clienteConPrecioDescuentoYTotalForjadosEsIgnoradoYSeRecalculaDesdeBd` (envía `precio`/`descuento`/`total` forjados y verifica que el backend los ignora y recalcula 1000.0 desde la BD). El rechazo por monto incorrecto del webhook ya estaba en `VentaServiceMercadoPagoTest.approved_ShouldRejectAmountMismatch`.
- [x] **Check 5 (IDs heredados string + duplicados):** ya cubierto por `cart-persistence.test.js` (normaliza/merge a 1 entrada, cantidad sumada, ID normalizado).
- [x] **Check 6 (regresiones):** compra sin sesión ya cubierta por `checkout-flow.test.js`; inactividad/401 por `session-timeout.test.js`; nuevo caso `exigirClienteParaComprar` sin sesión abre login y retorna false en `auth-orphan-keys.test.js`.
- [x] **Sin cambios de producción:** no se encontró ningún bug real; solo se agregaron tests. `application-prod.yml` intacto.

## Actualización Anterior: Limpieza de Claves de Auth Huérfanas (identidad sin token)

- [x] **Causa raíz:** quedaron claves heredadas `sintaxis_role`/`sintaxis_user` en `localStorage` sin `sintaxis_token` (restos de una sesión antigua). El código actual ya leía `sintaxis_rol`/`sintaxis_email`, pero nunca `sintaxis_role`/`sintaxis_user`, dejándolas huérfanas.
- [x] **Helper central (`app.js`):** nuevo `limpiarAuthLocalStorage()` y constante `CLAVES_AUTH_LOCALSTORAGE` que agrupa todas las claves de identidad (canónicas `sintaxis_token/rol/email/idCliente/esVip/puntos/puntosParaVip` + heredadas `sintaxis_role/sintaxis_user`). Nunca toca `sintaxis_carrito`.
- [x] **`esClienteAutenticado()`:** exige token no vacío (`trim`) **y** rol `ROLE_CLIENTE`; ya no confía en rol/usuario por sí solos.
- [x] **Restauración al cargar:** `restaurarEstadoAuthAlCargar()` detecta identidad sin token (`tieneClavesAuthSinToken()`) y limpia las claves huérfanas, renderizando el estado invitado.
- [x] **Reutilización del helper:** `cerrarSesion`, `limpiarSesionLocal` y `cerrarSesionPorInactividad` ahora llaman a `limpiarAuthLocalStorage()` en lugar de listas `removeItem` duplicadas.
- [x] **Backend (solo informe, sin cambios):** `/api/ventas`, `/api/clientes/mi-perfil`, historial y checkout validan JWT server-side; no confían en rol/usuario del frontend.
- [x] **Tests:** nuevo `src/test/js/auth-orphan-keys.test.js` (3 casos: rol/usuario sin token → no autenticado + claves limpiadas + CTA invitado; logout limpia todas las claves sin tocar carrito; sesión válida restaurada sin modal y carrito intacto). Se añadió stub `limpiarAuthLocalStorage` a `session-timeout.test.js`.

## Actualización Anterior: Defensa del Carrito (IDs canónicos) y Paso de Revisión Previa al Pago

- [x] **ID canónico de producto (`app.js`):** nuevo `normalizarIdProducto(id)` convierte IDs numéricos (string o number) a `number`; se usa en agregar, cambiar cantidad, eliminar, `resolverIdProductoCarrito` y en el payload de checkout. Elimina duplicados y fallos de borrado por comparaciones estrictas con IDs heredados.
- [x] **Normalización al cargar:** `cargarCarritoDesdeStorage()` / `normalizarCarritoPersistido()` parsean `sintaxis_carrito` con seguridad, descartan entradas inválidas (cantidad <= 0 o sin producto), normalizan IDs y fusionan duplicados sumando la cantidad. Al fusionar, el precio y los metadatos de la **última aparición válida** prevalecen (refleja el precio más reciente del backend). La versión normalizada se vuelve a persistir.
- [x] **Política de carrito (sin cambios):** el carrito sigue implícitamente ligado al cliente activo; se vacía en logout/expiración (`vaciarCarrito()`), persiste entre recargas, sin merge de invitados y sin migración por `userId`.
- [x] **Revisión previa al pago (`modal_pago.js` + `index.html` + `app.js`):** `finalizarCompra()` ahora abre `mostrarRevisionCompra()` (en lugar de ir directo al pago). El modal lista productos/cantidades/precios, muestra subtotal, descuento VIP y total resaltado, y ofrece "Volver y editar" y "Confirmar y pagar $X" (habilitado tras un único checkbox de confirmación). Se agregó un aviso de auditoría (`#cartAuditNotice`) sobre el botón "Finalizar Compra" con el total.
- [x] **Recálculo del total en backend (verificado, sin cambios):** `VentaService.guardar` recalcula `precioUnitario`, subtotal y total desde la BD (`producto.getPrecio()`) y aplica el descuento VIP solo desde el perfil del cliente (ignora cualquier descuento del navegador para `ROLE_CLIENTE`). El DTO de detalle no tiene campo de precio/total. El webhook rechaza montos que no coinciden con el total (`PagoMontoInvalidoException`). Cubierto por `guardar_ShouldPersistDetalleConPrecioServidorYSubtotal` y `guardar_ShouldApplyVipDiscountServerSide_WhenClienteIsVip`.
- [x] **Tests:** nuevos `src/test/js/cart-persistence.test.js` (5 casos: recarga, borrado, sin duplicados, normalización/merge de IDs heredados, `normalizarIdProducto`) y `src/test/js/checkout-review.test.js` (3 casos: ruteo a revisión, etiqueta del botón, contenido de revisión). Se añadió stub `normalizarIdProducto` a `checkout-flow.test.js`.

## Actualización Anterior: Restauración de Sesión en Recarga y Sincronización de UI Autenticada

- [x] **Frontend (`app.js`):** nuevo `restaurarEstadoAuthAlCargar()` restaura la sesión persistida desde `localStorage` (`sintaxis_token` / `sintaxis_rol`), normaliza el rol y oculta los modales de login/registro antes de renderizar la UI, tanto al evaluar el script como en `DOMContentLoaded`. El carrito (`sintaxis_carrito`) no se modifica.
- [x] **Landing sincronizada:** `actualizarUIAuth()` ahora invoca `actualizarUILandingSesion()`, que convierte los CTA de login/registro de la landing en "Mi Perfil"/"Ver catálogo" cuando hay sesión y los restaura al cerrar sesión, evitando mostrar un prompt de login a usuarios autenticados tras Ctrl+F5.
- [x] **Guarda del modal de login:** `toggleLoginModal(true)` no abre el modal si ya existe un token persistido; mantiene el estado autenticado y solo limpia la UI.
- [x] **Cache busting:** se actualizó el query `?v=` de `app.js` y `modal_pago.js` en `index.html` para que el navegador tome el fix tras recargas normales.
- [x] **Tests:** nuevo `src/test/js/auth-restore.test.js` cubre recarga con sesión + carrito intacto, bloqueo del modal con sesión activa y limpieza/restauración de CTA al cerrar sesión. Suite JS completa en verde y `mvn test` verificado con perfil `test` (H2).

## Actualización Anterior: Idempotencia de Alta de Clientes, Doble Submit y Deduplicación de Webhooks

- [x] **Email único de cliente (`Cliente`):** se agregó `@Column(unique = true, nullable = false)` al email del cliente para impedir duplicados físicos aun con carreras concurrentes.
- [x] **Alta idempotente (`ClienteService` / `AuthService`):** `ClienteService.guardar` fuerza `flush` y captura violaciones de integridad devolviendo el cliente ya existente cuando otra petición ganó la carrera; `AuthService.crearUsuarioInterno` traduce la colisión concurrente de email a `EmailYaExistenteException` (409) sin emitir tokens para cuentas ajenas, manteniendo el rol público forzado a `CLIENTE`.
- [x] **Deduplicación de webhooks (`MercadoPagoWebhookService` + `MercadoPagoWebhookEvent`):** cada notificación válida se identifica por `data.id + type` normalizado en la tabla `mercadopago_webhook_events` con restricción única compuesta; duplicados secuenciales se ignoran antes de consultar el gateway y colisiones concurrentes se absorben sin duplicar efectos. La validación de firma sigue primero (401 si inválida) y el webhook no crea clientes.
- [x] **Frontend sin doble envío (`app.js` / `modal_pago.js`):** guardas `enCurso` y botones deshabilitados con restauración de texto en `finally` para registro público, alta/edición de clientes y usuarios admin, confirmación de pago y creación de venta (`procesarCompraConMetodo`), evitando ventas o registros duplicados por doble clic/Enter.
- [x] **Tests:** nuevos casos de carrera de email en `ClienteServiceTest`/`AuthServiceTest`, restricción única en `ClienteRepositoryTest`, deduplicación/normalización de webhooks en `MercadoPagoWebhookServiceTest` y bloqueo de envíos concurrentes en `checkout-flow.test.js`.
- [x] **Verificación:** `mvn test -Dspring.profiles.active=test` → **564 tests, 0 failures, 0 errors, BUILD SUCCESS** (H2); `node --test src/test/js/*.test.js` → **33 tests OK**; `node --check` OK en `app.js` y `modal_pago.js`; sin cambios en `.env`.

## Última Actualización: CSP de Imágenes Externas y Atributos `autocomplete`

- [x] **CSP (`SecurityConfig`):** se mantiene `script-src 'self'` estricto y `object-src 'none'`; tras inspeccionar la red del navegador se identificó que las imágenes bloqueadas provienen de `encrypted-tbn{0..3}.gstatic.com` (miniaturas de productos cargadas por el admin). `img-src` usa una allowlist explícita sin `https:` genérico ni wildcards: `'self' data: blob: https://images.unsplash.com https://encrypted-tbn0.gstatic.com https://encrypted-tbn1.gstatic.com https://encrypted-tbn2.gstatic.com https://encrypted-tbn3.gstatic.com`. `style-src` mantiene `'self' 'unsafe-inline' https://fonts.googleapis.com`; `font-src` permite `https://fonts.gstatic.com`.
- [x] **Consola del navegador:** se agregaron atributos `autocomplete` semánticos a los campos de login, registro, recuperación de contraseña, usuarios admin y clientes (`username`, `email`, `one-time-code`, `given-name`, `family-name`, `tel`, `street-address`, `current-password`/`new-password`); el código OTP usa `inputmode="numeric"` y los formularios de catálogo/stock/subcategorías usan `autocomplete="off"`.
- [x] **Seguridad (`app.js`):** se escaparon las URLs de imagen y los `alt` al insertarlos en `src` de tarjetas de producto, carrito y tabla admin (antes se interpolaban directamente en `innerHTML`), cerrando una vía de inyección de atributos desde URLs de producto o `localStorage`.
- [x] **Regresión:** `SecurityConfigTest` valida la allowlist exacta de `img-src` (sin `https:` suelto ni `*`) y exige `script-src 'self'` exacto; `src/test/js/csp-static.test.js` verifica `autocomplete` semántico, autocomplete obligatorio en todos los campos password y que toda URL de imagen interpolada en `src` use `escapeHtml`; `payment-card-form.test.js` y `product-ux.test.js` conservan las actualizaciones previas.
- [x] **Restricciones respetadas:** no se modificaron `.env` ni configuración no relacionada.
- [x] **Tests:** `mvn test -Dspring.profiles.active=test` → **559 tests, 0 failures, 0 errors, BUILD SUCCESS** (H2); `node --test src/test/js/*.test.js` → **32 tests OK**; `node --check` OK en los tres JS modificados.

## Actualización Anterior: Eliminación de Manejadores Inline y Endurecimiento CSP

- [x] **CSP (`SecurityConfig`):** se mantiene `script-src 'self'` estricto; se permite `'unsafe-inline'` solo en `style-src`, junto con `https://fonts.googleapis.com`; `font-src` permite `https://fonts.gstatic.com`; `img-src` permite `data: blob: https://images.unsplash.com` para las imágenes fallback del catálogo.
- [x] **Cero manejadores inline:** `index.html`, `app.js`, `modal_pago.js`, `simulated-checkout.html` e `inactivity_modal_snippet.html` dejaron de usar `onclick`, `onsubmit`, `onchange`, `oninput`, `onerror`, `onmouseover`/`onmouseout` y URLs `javascript:`. `app.js` usa delegación global (`data-action`, `data-submit-action`, `data-change-action`, `data-input-action`) y un listener de captura para fallbacks de imágenes; el pago usa `data-pay-action`/`data-pay-method` y el checkout simulado se movió a `simulated-checkout.js`.
- [x] **Interacciones preservadas:** catálogo, filtros, carrito, login/registro/recuperación, panel admin, modales, detalle con galería/zoom, recibos, pagos e inactividad mantienen su comportamiento y accesibilidad; el logo usa una clase CSS `brand-logo-hover` para el efecto hover.
- [x] **Regresión:** `SecurityConfigTest` valida las fuentes/estilos/imágenes y exige `script-src 'self'` exacto; nuevo `src/test/js/csp-static.test.js` verifica ausencia de manejadores inline, URLs `javascript:` y scripts inline en los estáticos; `payment-card-form.test.js` y `product-ux.test.js` actualizados a los nuevos atributos/archivo externo.
- [x] **Seguridad:** se escapó el nombre del producto antes de insertarlo en `innerHTML` del modal de stock.
- [x] **Restricciones respetadas:** no se modificaron `.env` ni configuración no relacionada.
- [x] **Tests:** `mvn test -Dspring.profiles.active=test` → **558 tests, 0 failures, 0 errors, BUILD SUCCESS** (H2); `node --test src/test/js/*.test.js` → **29 tests OK**; `node --check` OK en los tres JS modificados.

## Actualización Anterior: Hallazgos de Auditoría de Seguridad (Rate Limiting, CSP y Swagger Prod)

- [x] **Rate limiting (`ce2d57e`):** se agregó Bucket4j 8.10.1. `POST /api/auth/login` limita por IP (default 10/min) y `POST /api/auth/forgot-password` por email (default 3/hora, adicional al cooldown de 60 s). Al exceder responde `429 Too Many Requests` con header `Retry-After` en segundos y cuerpo JSON uniforme. Límites configurables por `app.security.rate-limit.*` con variables de entorno `AUTH_RATE_LIMIT_*`.
- [x] **CSP (`06fa8ab`):** `SecurityConfig` emite `Content-Security-Policy-Report-Only` con `'self'` para scripts, estilos, imágenes, fuentes y conexiones (`default-src`, `script-src`, `style-src`, `img-src`, `connect-src`, `font-src`, `object-src 'none'`, `base-uri 'self'`, `frame-ancestors 'none'`). No se envía `Content-Security-Policy` aplicada; queda solo en modo reporte.
- [x] **Swagger:** ya estaba deshabilitado exclusivamente en `src/main/resources/application-prod.yml` con `springdoc.api-docs.enabled=false` y `springdoc.swagger-ui.enabled=false`; no se requirió diff adicional.
- [x] **Tests:** nuevos `RateLimitIntegrationTest` (login 429 por IP y forgot-password 429 por email con `Retry-After`) y caso CSP en `SecurityConfigTest`; `AuthControllerTest` actualizado con el mock del limitador. Suite completa: **557 tests, 0 failures, 0 errors, BUILD SUCCESS** en perfil `test` (H2).
- [x] **Restricciones respetadas:** no se modificaron `.env` ni archivos de configuración no relacionados; límites y tests usan propiedades/variables de entorno.

## Actualización Anterior: Acentos Dorados con Botones Cian y Toques Magenta

- [x] **Botones revertidos a cian:** los `btn-primary` de login, registro, recuperación, pago, formularios admin, recibo y confirmación de stock volvieron al cian original. Los tabs del admin y “Nueva Subcategoría” también volvieron al cian.
- [x] **Magenta puntual:** “Cerrar Sesión” y todos los “Eliminar” (carrito, usuarios, clientes, productos, subcategorías y confirmación destructiva) usan `--accent-magenta` (`#EC4899`). “Stock Crítico” usa el mismo magenta como acento.
- [x] **Superficies intactas:** se conservan los bordes dorados, hairlines, inputs con foco dorado, toolbar/cabeceras admin, métricas, tablas y montos dorados; el resumen de pago y el recibo mantienen sus acentos dorados.
- [x] **Toques magenta menores:** brillo magenta muy sutil en las superficies de modales y en el pie del carrito, sin alterar la jerarquía dorada.
- [x] **Sin cambios funcionales ni secretos:** no se tocó lógica de negocio, autenticación, carrito ni pagos; no se modificaron `.env` ni configuración. Cache-busting actualizado a `?v=20261214-gold-magenta`.
- [x] **Tests:** `mvn test` perfil `test` → **554 tests, 0 failures, BUILD SUCCESS**; Node → **26 tests OK**. Verificación visual en escritorio (1440 px) de login, carrito y panel admin.

## Actualización Anterior: Acentos Dorados en Login, Carrito, Pago y Panel Admin

- [x] **Login / Registro / Recuperación:** paneles con borde y hairline dorados, superficie con halo cálido y una pizca de magenta, inputs con foco dorado. Los CTA volvieron al cian.
- [x] **Carrito y Pago:** se reforzó el dorado del drawer (borde, hairline superior, resumen tipo ledger, total y pista VIP) y se aplicó el mismo tratamiento al resumen y a los métodos del modal de pago.
- [x] **Panel Admin:** cabecera, toolbar, métricas, tablas y páginas internas (productos, usuarios, clientes, subcategorías, ventas, stock, formularios y recibo) usan bordes dorados, gradientes suaves y valores monetarios dorados.
- [x] **Responsive:** se mejoró el header del panel admin en mobile (acciones en fila propia) y los tabs quedan en una sola línea con scroll horizontal.
- [x] **Tests:** `mvn test` perfil `test` → **554 tests, 0 failures, BUILD SUCCESS**; Node → **26 tests OK**.

## Actualización Anterior: Acentos Dorados en el Carrito

- [x] **Carrito:** el drawer (`cart-drawer`), header y footer usan bordes dorados suaves y gradientes radiales/lineales con `--accent-gold`, manteniendo intacta la funcionalidad de compra.
- [x] **Ítems:** las tarjetas de producto en el carrito tienen fondo con tinte dorado sutil, borde dorado al hover y miniatura con borde `--accent-gold-line`.
- [x] **Resumen:** el bloque `cart-summary` replica el estilo del “ledger” de la home (borde dorado, filas con separador punteado y valores en `--accent-gold`); el total y el descuento VIP también usan dorado, y la pista VIP es una tarjeta dorada suave.
- [x] **Sin cambios funcionales:** no se tocó `app.js`, el HTML del carrito ni el flujo de checkout; solo CSS. No se tocaron `.env` ni configuración.
- [x] **Verificación visual:** revisado en escritorio (1440 px) y mobile (390 px) con datos simulados en el DOM, sin overflow horizontal.
- [x] **Tests:** `mvn test` perfil `test` → **554 tests, 0 failures, BUILD SUCCESS**; Node → **26 tests OK**.

## Actualización Anterior: Remoción del Contacto en la Sección Soporte

- [x] **Home:** se eliminaron del bloque de soporte las líneas informativas `Soporte: soporte@terrahsa.com` e `Instagram: @terrahsa`.
- [x] **Limpieza:** se retiraron las clases sin uso `landing-support-info`, `landing-support-label` y `landing-support-value` de `styles.css`.
- [x] **Sin cambios colaterales:** se mantienen la sección “¿Necesitás una mano?”, el riel `03 / Soporte`, los enlaces internos de cuenta/tienda y el footer de Terrahsa. No se tocaron `.env` ni configuración.
- [x] **Tests:** `mvn test` perfil `test` → **554 tests, 0 failures, BUILD SUCCESS**; `node --check app.js` OK.

## Actualización Anterior: Identidad Terrahsa y Soporte No Interactivo

- [x] **Branding:** “Sintaxis” se mantiene como nombre principal en el logo, topbar y hero. El footer ahora indica `© 2026 Terrahsa. Todos los derechos reservados.` con la línea secundaria `Sintaxis es una plataforma de Terrahsa.`
- [x] **Soporte sin salidas:** se eliminaron el `mailto:` y el enlace externo de Instagram. El email y el usuario se muestran como texto plano (`Soporte: soporte@terrahsa.com`, `Instagram: @terrahsa`), sin hover, `cursor: pointer` ni comportamiento clickeable.
- [x] **Estilos:** nuevas clases `landing-support-info/label/value` y `landing-footer-brand/parent`; se retiró la regla `.landing-support-links`. Sin cambios de layout, colores ni responsive.
- [x] **Verificación visual:** revisado en escritorio (1440 px) y mobile (390 px), sin overflow horizontal y con alineación correcta de las líneas informativas y del footer.
- [x] **Tests:** `mvn test` perfil `test` → **554 tests, 0 failures, BUILD SUCCESS**; Node → **26 tests OK**.

## Actualización Anterior: Rediseño de la Landing Page (Guía de Compra y Puntos)

- [x] **Nuevo enfoque visual:** portada tipo “guía de campo” técnica, alineada a la izquierda, con rieles numerados (`01 / Cómo comprar`, `02 / Programa de puntos`, `03 / Soporte`), tipografía Inter + JetBrains Mono y la paleta existente. Se sumó un acento dorado (`--accent-gold: #E7B25B`) exclusivo para fidelización.
- [x] **Hero:** titular “Comprá. Sumá. Subí de nivel.”, propuesta de valor, CTAs “Crear mi cuenta” / “Iniciar sesión” y pase “Sintaxis · Club” con el beneficio VIP. Todos los accesos reutilizan los modales existentes y ocultan la portada antes de abrirlos (evita conflictos de z-index).
- [x] **Cómo comprar:** tres pasos con iconos SVG y numeración real (cuenta → catálogo → pago), acciones para registrarse o ir al catálogo.
- [x] **Puntos y beneficios:** sección destacada en dorado con ledger de la lógica real: 1 punto por cada $10, 100 puntos para VIP, 10% de descuento; aclaración de acreditación en `Pagada`/`Entregada` y ajuste en cancelaciones/reembolsos.
- [x] **Soporte y footer:** email de soporte e Instagram, enlaces funcionales a cuenta y catálogo, términos/privacidad informativos y copyright. Se añadieron `meta description` y `theme-color`.
- [x] **Frontend (`app.js`):** nuevos helpers `irAlCatalogoDesdeLanding`, `abrirRegistroDesdeLanding`, `abrirLoginDesdeLanding` y `abrirRecuperarPasswordDesdeLanding`; no se modificó ningún endpoint ni flujo de negocio.
- [x] **Responsive/a11y:** diseño mobile-first, sin overflow horizontal a 390 px, foco visible, `prefers-reduced-motion`, `main` landmark y contraste verificado con Lighthouse (94 accesibilidad; solo quedan avisos previos de labels en los selects del catálogo).
- [x] **Tests:** `mvn test` perfil `test` → **554 tests, 0 failures, BUILD SUCCESS**; `node --test src/test/js/*.test.js` → **26 tests OK**. Se actualizó el ancla de `admin-user-errors.test.js` para incluir el helper async `leerMensajeErrorBackend` ya presente en el árbol de trabajo.

## Actualización Anterior: Color del Apellido en la Tabla Usuarios (Panel Admin)

- [x] **Frontend (`app.js`):** en `renderizarTablaUsuarios`, la celda de Apellido pasó de `color: var(--text-secondary)` a `color: var(--text-main)`, igualando el estilo de la tabla Clientes (`.product-title` → `--text-main`, blanco `#F3F4F6`).
- [x] **Sin cambios estructurales:** se conservaron la columna Apellido, el `padding`, el `font-size` y el resto de la fila; solo se modificó el color del texto.
- [x] **Verificación:** `mvn test` con perfil `test` (H2) → **554 tests, 0 failures, 0 errors, BUILD SUCCESS**.

## Actualización Anterior: Sincronización Bidireccional Usuario ↔ Cliente

- [x] **Modelo:** `Usuario` (lado propietario del `@OneToOne` vía `cliente_id_cliente`) comparte `nombre`, `apellido` y `email` con `Cliente`; `telefono` y `direccion` viven solo en `Cliente` como fuente de verdad, sin duplicar columnas en `Usuario`.
- [x] **Edición de Cliente → Usuario:** `ClienteService.actualizar` ahora es `@Transactional` y sincroniza nombre/apellido/email al `Usuario` vinculado en la misma transacción. Si la relación inversa no está inicializada, resuelve el usuario por `UsuarioRepository.findByClienteIdCliente`. Valida además que el nuevo email no pertenezca a otro usuario (409).
- [x] **Edición de Usuario → Cliente:** `AuthService.actualizarUsuario` propaga nombre/apellido/email y los nuevos campos opcionales `telefono`/`direccion` de `UsuarioUpdateDTO` al `Cliente` asociado. Si no se envían, conserva los valores cargados desde la ficha del cliente.
- [x] **Vista Usuarios:** `UsuarioResponseDTO` expone `idCliente`, `telefono` y `direccion` proyectados desde el `Cliente`, por lo que la pestaña Usuarios refleja inmediatamente los cambios hechos en Clientes. Se mantiene el constructor histórico de 6 campos.
- [x] **Frontend admin:** el modal de Usuario captura Teléfono/Dirección (solo se persisten para rol CLIENTE) y la tabla Usuarios muestra ambas columnas; POST y PUT envían los campos.
- [x] **Atomicidad verificada:** nuevo `UsuarioClienteRollbackIntegrationTest` (H2 real, sin mocks del flujo transaccional) fuerza un fallo de persistencia en `Cliente` y comprueba que la excepción se propaga desde el controlador y que la transacción revierte también `Usuario`, sin éxito parcial. No se agregó `try-catch` en el controlador ni un `@RestControllerAdvice` global.
- [x] **Tests:** nuevos `UsuarioClienteSyncIntegrationTest` (3, H2 real), `UsuarioClienteRollbackIntegrationTest` (1, H2 real) y casos unitarios en `AuthServiceTest`/`ClienteServiceTest`. Suite completa **554 tests, 0 failures, 0 errors, BUILD SUCCESS** y **26 tests Node** pasando. No se modificaron clases de seguridad ni el flujo de login/registro/tokens.

## Actualización Anterior: Manejo Amigable de Errores en Alta de Usuarios (Admin)

- [x] **409 Conflict:** `guardarUsuarioAdmin` muestra “Error: El correo electrónico ya está registrado. Por favor, usa otro.” sin intentar parsear el body ni lanzar una excepción JS.
- [x] **Otros estados:** 400, 401, 403 y 5xx tienen mensajes claros; los errores de red (`TypeError`) muestran un aviso de conexión en lugar del mensaje técnico.
- [x] **Sin cambios de backend:** el 409 sigue siendo la respuesta correcta del servidor; solo se ajustó `app.js`.
- [x] **Tests:** nuevo `src/test/js/admin-user-errors.test.js` (3 casos) verifica 409, 400/500 y alta exitosa. `node --check app.js` OK y **26 tests Node pasando**.
- **Restricciones respetadas:** no se modificaron `.env` ni `docker-compose.yml`.

## Actualización Anterior: E2E Backoffice/Storefront y Endurecimiento Zero-Trust de Detalle de Venta

- [x] **E2E integral:** nuevo `BackofficeStorefrontEndToEndIntegrationTest` (H2, perfil `test`, JWT real) cubre alta de Celular/Accesorio por ADMIN, alta de Cliente/Empleado con `apellido` persistido, RBAC de CLIENTE, compra anónima bloqueada, compra en efectivo con stock reservado, puntos VIP al confirmar Pagada y doble confirmación sin duplicados.
- [x] **Zero-trust de precios y roles:** el registro público con `rol=ADMIN` persiste como CLIENTE; el token de CLIENTE no accede al backoffice; precios/totales/puntos falsos enviados en la venta y en el detalle se ignoran y se recalculan desde la base de datos.
- [x] **Bug corregido:** `DetalleVentaRequestDTO` rechazaba con 400 payloads con campos extra de precio; ahora usa `@JsonIgnoreProperties(ignoreUnknown = true)` para ignorarlos sin aceptarlos, manteniendo el cálculo server-side.
- [x] **Credenciales de test:** las nuevas pruebas resuelven la contraseña con `System.getenv().getOrDefault("E2E_TEST_PASSWORD", ...)`; no se agregaron secretos al código.
- **Tests:** suite completa **546 tests, 0 failures, 0 errors, BUILD SUCCESS**; Node tests y `node --check` verificados.
- **Restricciones respetadas:** no se modificaron `.env`, `.env.example` ni `docker-compose.yml`.

## Actualización Anterior: Cierre del Fix de Apellido Admin + E2E de Puntos VIP

- [x] **Causa raíz del apellido:** el frontend ya enviaba `apellido` en el POST de alta, pero `AuthService.crearUsuarioInterno` no lo copiaba a `Usuario`; además `UsuarioResponseDTO` y `UsuarioUpdateDTO` no lo exponían. El dato se descartaba silenciosamente en el backend.
- [x] **Fix completo:** se mapea `apellido` en alta, listado, consulta y edición; el PUT sincroniza también `Cliente.apellido` cuando el usuario tiene perfil comercial. El modal admin exige el campo (`required`, `maxlength=50`) y `app.js` lo envía en POST/PUT y lo recupera al editar.
- [x] **Regresión cubierta:** `AuthSecurityIntegrationTest` verifica alta admin de CLIENTE/EMPLEADO/ADMIN, persistencia en `Usuario` y en `Cliente`, y actualización por PUT en ambas entidades.
- [x] **Nuevo E2E de puntos VIP:** `VipPointsEndToEndIntegrationTest` (H2, perfil `test`) cubre alta de cliente/producto, venta Pendiente, confirmación a Pagada y a Entregada, cálculo server-side de puntos (2000/10 = 200), decremento de stock y doble confirmación sin duplicar puntos ni stock.
- **Tests:** suite completa **542 tests, 0 failures, 0 errors, BUILD SUCCESS**; 23 tests Node y `node --check` OK.
- **Restricciones respetadas:** no se modificaron `.env`, `.env.example` ni `docker-compose.yml`.

## Actualización Anterior: Persistencia de Puntos VIP y Apellido de Usuario

- [x] **Causa raíz de puntos:** `VentaService.guardar` asignaba `detalles` con `Stream.toList()` (lista inmutable). Al confirmar la venta, Hibernate intentaba limpiar/mergear la colección y lanzaba `UnsupportedOperationException`, revirtiendo la transacción antes de persistir los puntos. Ahora se guarda una copia mutable (`ArrayList`).
- [x] **Estados que otorgan puntos:** se centralizó `ESTADOS_QUE_OTORGAN_PUNTOS = {Pagada, Entregada}`. Antes `Pendiente → Entregada` no otorgaba puntos aunque se considerara un estado pagado; ahora sí, manteniendo idempotencia por `puntosOtorgados`. Las ventas online de Mercado Pago no pueden pasar manualmente a `Entregada`.
- [x] **Persistencia verificada en H2 real:** nuevos tests de integración comprueban puntos persistidos tras confirmación admin (`Pagada`), transición directa a `Entregada` y webhook `approved` de Mercado Pago, incluyendo que una segunda confirmación no duplica puntos.
- [x] **Apellido de usuario:** se agregó `apellido` a `Usuario`, `UsuarioResponseDTO` y `UsuarioUpdateDTO`; se mapea en alta, listado, consulta y edición. El panel admin muestra una columna “Apellido” y el formulario de edición lo carga y envía. Hibernate lo agregará con `ddl-auto=update`.
- [x] **Aislamiento de tests:** los contextos de pagos simulados usan bases H2 propias para evitar colisiones de PK entre Spring contexts con `DB_CLOSE_DELAY=-1`.
- **Tests:** suite completa **537 tests, 0 failures, 0 errors, BUILD SUCCESS**; `node --check` OK en `app.js`.
- **Restricciones respetadas:** no se modificaron `.env`, `.env.example` ni `docker-compose.yml`.

## Actualización Anterior: Endurecimiento de Registro, Actualización de Usuarios y Login Genérico

- [x] **Registro público forzado a CLIENTE:** `AuthService.register` usa la constante `ROL_REGISTRO_PUBLICO = Rol.CLIENTE` y nunca lee `dto.getRol()`; se agregó prueba de regresión unitaria para `ADMIN`/`EMPLEADO` y una integración H2 que verifica que el JWT emitido no accede a endpoints de ADMIN.
- [x] **`actualizarUsuario` endurecido:** email normalizado (trim + minúsculas), validación de duplicados contra `Usuario` y `Cliente` excluyendo el propio perfil, sincronización del email del cliente asociado y uso de `parsearRol` para roles inválidos/nulos.
- [x] **Cambio de rol privilegiado:** defensa en profundidad en el servicio; solo un `ROLE_ADMIN` autenticado puede cambiar el rol de un usuario, además del `@PreAuthorize("hasRole('ADMIN')")` existente en el controlador.
- [x] **Login sin enumeración de cuentas:** email normalizado, captura de `BadCredentialsException`/`UsernameNotFoundException` y respuesta única `401 "Credenciales inválidas"`; el usuario desaparecido tras autenticar tampoco filtra su inexistencia. `AuthController.login` ahora usa `@Valid`.
- [x] **Tests:** nuevos casos unitarios y de integración real H2 (sin mocks del flujo) para registro con rol forzado, login genérico, email duplicado en edición y cambio de rol. Suite completa: **532 tests, 0 failures, 0 errors, BUILD SUCCESS**.
- **Restricciones respetadas:** no se modificaron `docker-compose.yml` ni `.env`; los cambios son solo Java y tests.

## Actualización Anterior: Eliminación de Secretos JWT Hardcodeados en Tests

- [x] **`JwtServiceTest`:** `testSecret` ahora se resuelve con `System.getenv().getOrDefault("JWT_SECRET", "clave-falsa-para-tests-123456789")`; se eliminó la clave Base64 hardcodeada.
- [x] **`TokenBlacklistServiceTest`:** `SECRET_KEY_STRING` ahora usa `System.getenv().getOrDefault("JWT_TEST_SECRET", "clave-falsa-para-tests-123456789")`; se eliminó la clave hardcodeada.
- [x] **`application-test.yml`:** `jwt.secret=${JWT_SECRET:clave-falsa-para-tests-123456789}` reemplaza la clave en texto plano.
- [x] **Auditoría de secretos:** `git grep` de las claves antiguas sin coincidencias; búsqueda de patrones reales (AWS, claves privadas, GitHub/Slack tokens, MP `APP_USR-`) sin hallazgos.
- [x] **Gitleaks 8.30.1:** escaneo sobre 189 archivos rastreados de `src/main` + `src/test` (1.09 MB) → `no leaks found` (exit 0).
- **Tests:** suite completa **517 tests, 0 failures, 0 errors, BUILD SUCCESS**; los tests JWT objetivo también pasan.
- **Restricciones respetadas:** no se modificaron `.env` ni `.gitignore`; no se usó `--no-verify`.

## Actualización Anterior: Fix del Checkout Simulado Local (Perfil dev y Errores Transparentes)

- [x] **Causa raíz:** `SPRING_PROFILES_ACTIVE=dev` dentro de `.env` no activa perfiles al ejecutar localmente con `spring-dotenv` (se carga como property source, no como variable de entorno). El controlador `@Profile("dev")` no se registraba y `/api/pagos/simulado/**` devolvía 404, mostrando el fallback genérico.
- [x] **Perfil local por defecto:** `application.yml` define `spring.profiles.default=dev`; en producción `SPRING_PROFILES_ACTIVE=prod` (variable de entorno) tiene prioridad y `ProductionSafetyValidator` sigue bloqueando `MP_SIMULATION_ENABLED=true`.
- [x] **Diagnóstico del backend:** nuevo `SimulatedMercadoPagoUnavailableController` (`@Profile("!dev")`) responde 503 con un mensaje explícito cuando la simulación no está disponible, en lugar de un 404 opaco. `MercadoPagoService.simularPago` separó los mensajes de “simulación deshabilitada” y “prohibida en prod”.
- [x] **Frontend transparente:** `simulated-checkout.html` lee `res.text()` + JSON, muestra el `error`/`message` real del backend y da pistas específicas para 401, 403, 404 y 503. El preflight de `app.js` ahora menciona el perfil `dev`.
- [x] **Tests:** nuevos `SimulatedPaymentFlowIntegrationTest` (aprobado, rechazado, doble simulación con mensaje real) y `SimulatedPaymentUnavailableIntegrationTest` (perfil no-dev → 503). Suite: **513 tests Maven** (`0 failures, 0 errors`) y **23 tests Node** pasando.

## Actualización Anterior: Endurecimiento P0/P1 de Seguridad (Auth, Pagos, Stock y Uploads)

- [x] **JWT / logout real:** `TokenBlacklistService` ahora deriva la clave igual que `JwtService` (bytes UTF-8 crudos con `Keys.hmacShaKeyFor`), por lo que el logout revoca de verdad. `AuthService.logout` ya no devuelve HTTP 200 si la revocación falla.
- [x] **Revocación por contraseña:** el JWT incluye la huella `tv` (SHA-256 del secreto + hash BCrypt). Cambiar o resetear la contraseña invalida inmediatamente todos los tokens previos sin agregar estado extra.
- [x] **Usuarios inactivos:** `UserDetailsServiceImpl` marca `enabled=false` según `Usuario.activo`; el login responde 403 (`DisabledException`) y los tokens existentes dejan de servir. El `JwtAuthFilter` ya no reutiliza un `Authentication` residual del hilo: el token es la única fuente de verdad.
- [x] **Recuperación de contraseña:** OTP generado con `SecureRandom`, guardado hasheado (SHA-256), con email obligatorio en `ResetPasswordDTO`, máximo 5 intentos, expiración de 10 minutos, cooldown de 60 s por cuenta, sin loguear el código por defecto (`app.security.reset-code-logging=false`) y con revocación de sesiones al completar.
- [x] **Mercado Pago:** `crearPreferencia` exige venta `Pendiente`; la simulación requiere propiedad habilitada + perfil `dev` y no existe con perfil `prod` (`ProductionSafetyValidator` falla el arranque si `MP_SIMULATION_ENABLED=true`). Un pago aprobado sobre una venta terminal se marca `APPROVED_ON_TERMINAL_SALE_REFUND_REQUIRED` y se alerta para reembolso manual.
- [x] **Ventas y stock:** `actualizar` solo permite ventas `Pendiente`; el decremento atómico exige `p.activo = true`; nuevo job `VentaPendienteExpiryJob` cancela ventas Pendientes abandonadas y libera stock (configurable por `VENTAS_PENDIENTES_*`).
- [x] **Uploads:** nuevo `ImagenStorageService` valida magic bytes (JPG/PNG/GIF/WEBP), genera nombre/extensión en el servidor, confina rutas al directorio de uploads y sirve con `X-Content-Type-Options: nosniff`. Se eliminó `file:uploads/` de `static-locations` para impedir acceso estático directo.
- [x] **Frontend:** se eliminaron los campos de número de tarjeta, vencimiento, CVV y titular del modal; el formulario de reset ahora envía email; se quitaron CBU/alias hardcodeados.
- [x] **Config/Docker:** `.dockerignore` evita enviar `.env` al daemon; Compose fija `SPRING_PROFILES_ACTIVE=dev` por defecto (producción debe usar `prod` y simulación apagada).
- **Tests:** 509 tests Maven (`0 failures`, `0 errors`) con H2; nuevos tests reales sin mocks de clave: `AuthSecurityIntegrationTest`, `VentaPendienteExpiryIntegrationTest`, `ImagenStorageServiceTest`.
- **Pendiente operativo:** el contenedor sigue necesitando `ADMIN_EMAIL` y `ADMIN_PASSWORD` en su entorno; no se agregaron credenciales al repo.

## Auditoría Técnica y Propuesta 005 (Sin cambios de código)

- [x] **Auditoría completa:** revisión de backend, frontend, Docker, configuración y tests; suite verificada con **493 tests Maven** (`0 failures`, `0 errors`) y **23 tests Node**.
- [x] **Hallazgos P0:** arranque Docker incompleto (faltan `ADMIN_EMAIL`/`ADMIN_PASSWORD`, `sslmode=require` contra PostgreSQL local y puerto 8081 vs URLs 8080), login de usuarios inactivos, OTP con `java.util.Random` y en logs, uploads sin validación, simulación de Mercado Pago activa en `.env`, borrado de venta sin reponer stock y puntos no atómicos.
- [x] **Entregable:** `specs/005-produccion-docker/{spec,plan,tasks}.md` con el alcance propuesto de endurecimiento P0 + Dockerización de producción.
- **Pendiente:** aprobación del spec para implementar. No se modificó código de aplicación.

## Última Actualización: Renombre del Botón de Catálogo

- [x] **UI:** el botón visible para ADMIN/EMPLEADO pasó de “⚡ Sincronizar API” a “⚡ Actualizar catálogo” en `app.js`; se actualizó el comentario correspondiente en `index.html`.
- [x] **Sin cambios funcionales:** conserva el icono y sigue ejecutando `cargarProductos()` exactamente igual.
- **Verificación:** 23 tests Node pasando y `node --check` OK.

## Actualización Anterior: Formulario Simulado de Tarjeta en Crédito y Débito

- [x] **Crédito y débito:** ambos métodos muestran el mismo formulario de simulación local con número de tarjeta de 16 dígitos, vencimiento MM/AA, CVV/CVC, titular, franquicia y cuotas (solo crédito).
- [x] **Aviso claro:** se agregó el banner “Simulación manual local” indicando que los datos no se envían a Mercado Pago, no se almacenan y no deben ser reales.
- [x] **Formato/validación:** se restauraron `formatearNumeroTarjeta` (bloques de 4, máximo 16 dígitos) y `formatearVencimientoTarjeta` (MM/AA automático), con campos requeridos.
- [x] **Sin regresiones:** `confirmarPagoConDatos` sigue delegando en `procesarCompraConMetodo`, y los controles/banners de simulación (`aprobar` / `rechazar`) permanecen intactos.
- **Suite Verificada:** 23 tests Node pasando, `node --check` OK en `modal_pago.js` y verificación en navegador de las pestañas Crédito/Débito a 375px sin errores de consola.

## Actualización Anterior: DetalleVenta Persistido y Visible para Cliente y Admin

- [x] **Persistencia:** `DetalleVenta` ahora guarda `subtotal`; `VentaService.guardar` persiste producto, cantidad, precio unitario verificado en base de datos y subtotal por línea, manteniendo la reducción atómica de stock.
- [x] **DTOs limpios:** `DetalleVentaResponseDTO` expone `nombreProducto` + alias `productoNombre`, cantidad, precio unitario y subtotal; `VentaResponseDTO` agrega `emailCliente`; perfil, mis-ventas y endpoints admin serializan detalles sin entidades JPA.
- [x] **Cliente:** el historial de Mi Perfil muestra un bloque expandible “Ver detalle” con productos, cantidades, precio unitario, subtotal, descuento VIP y total; el recibo y la confirmación post-compra renderizan la misma tabla itemizada.
- [x] **Admin/Empleado:** la tabla de Ventas agrega “🔍 Ver detalle”, que abre el comprobante itemizado con cliente, email, estado, método de pago, totales e impresión/descarga.
- [x] **Tests:** nuevos casos de persistencia en `VentaServiceTest` / `DetalleVentaTest` y pruebas de integración H2 para perfil del cliente y endpoints admin (`GET /api/ventas`, `GET /api/ventas/{id}`).
- **Suite Verificada:** 493 tests Maven (`0 failures, 0 errors`), 19 tests Node pasando, `node --check` OK y verificación en navegador 375px/1440px con detalles cliente/admin, recibos y cero errores de consola.

## Actualización Anterior: Constitución de Seguridad y Guardrails para IA

- [x] **`docs/constitution.md`:** se agregó la sección innegociable “Security & Data Integrity Constitution” con Zero Trust de payloads, RBAC obligatorio, concurrencia/idempotencia y prohibición de secretos hardcodeados.
- [x] **`AGENTS.md`:** se agregó el “Active Security Guardrail Protocol” que obliga a aplicar seguridad y tests en cada cambio, corregir vulnerabilidades detectadas y detenerse con `⚠️ SECURITY ALERT` ante pedidos que debiliten autenticación, precios/roles, endpoints o locks.
- **Verificación:** cambios exclusivamente documentales; no se modificó código de aplicación ni se ejecutaron tests.

## Actualización Anterior: Producto, UX y Pulido Visual (Sintaxis Tech Store)

- [x] **Marca unificada:** `<title>`, landing, header, modales de login/registro, textos visibles, footer y recibos usan **Sintaxis**; se eliminó el texto visible “Terra HSA” y se mantuvo el logo oficial.
- [x] **Catálogo:** nuevo helper puro `aplicarFiltrosCatalogo` (búsqueda, estado, stock, orden), toggle “Solo con stock”, filtros de categoría existentes, orden por precio y estados vacíos con CTA para limpiar filtros.
- [x] **Carrito y VIP:** resumen con subtotal, descuento VIP del 10% y total estimado; animación del badge; apertura del detalle de producto; sincronización del estado VIP desde `/api/clientes/mi-perfil`; feedback con toasts y CTA en carrito vacío.
- [x] **Mi Perfil y recibos:** barra de progreso hacia el siguiente nivel VIP usando `puntosParaVip` real; botón “Recibo” en el historial para ver, imprimir y descargar un comprobante HTML branded Sintaxis con detalle, subtotal, descuento y total.
- [x] **Backend mínimo:** `PerfilConHistorialDTO` y `ClienteService.obtenerPerfilConHistorial` exponen `puntosParaVip` y `pesosPorPunto`; tests de servicio y controlador actualizados.
- [x] **Responsive:** CSS mobile-first para 375px (sin overflow horizontal), carrito a `100vw`, toolbar/admin con scroll y rejillas de una columna; verificación en navegador 375px y 1440px sin overflow ni errores de consola.
- **Suite Verificada:** 490 tests Maven (`0 failures, 0 errors`) sobre H2/test, 17 tests Node pasando, `node --check` OK en `app.js` y `modal_pago.js`.

## Actualización Anterior: Endurecimiento de Seguridad y Concurrencia (Registro, Checkout, Stock e Idempotencia)

- [x] **Registro público bloqueado a CLIENTE:** `AuthService.register` ignora cualquier `rol` enviado por el navegador y siempre crea `Rol.CLIENTE`. También ignora `idCliente`, por lo que nadie puede apropiarse de un perfil existente desde el registro público. `RegisterRequestDTO.rol` pasó a ser opcional y `idCliente` quedó documentado como legado.
- [x] **Creación de staff solo por ADMIN:** nuevo `POST /api/auth/usuarios` (`@PreAuthorize("hasRole('ADMIN')")`) que llama a `AuthService.crearUsuarioAdmin` y valida el rol solicitado. El panel admin ya no usa `/api/auth/register` para crear usuarios; usa el nuevo endpoint.
- [x] **Checkout server-side:** para `ROLE_CLIENTE`, `VentaService.guardar` fuerza `estado = "Pendiente"`, ignora el `descuento` del navegador y solo aplica el 10% VIP calculado desde el perfil real. Para `ADMIN/EMPLEADO` el descuento se acota entre 0 y el subtotal. Los puntos solo se otorgan si el estado inicial es `Pagada` (backoffice).
- [x] **Endpoints protegidos:** `PATCH /api/auth/usuarios/{id}/asociar-cliente` y `GET /api/auth/clientes-sin-usuario` exigen `ROLE_ADMIN`; `SecurityConfig` ahora cubre `/api/auth/usuarios`, `/api/auth/usuarios/**` y `/api/auth/clientes-sin-usuario`.
- [x] **Stock sin sobreventa:** `ProductoRepository.reducirStockAtomico` decrementa con condición `stock >= cantidad` en la base de datos (sin cambios de esquema). `VentaService` consolida líneas duplicadas por producto antes de validar/decrementar; si no hay filas actualizadas lanza `StockInsuficienteException` y la transacción revierte.
- [x] **Idempotencia y NPE:** `VentaRepository.findByIdForUpdate` usa bloqueo pesimista en webhooks y cambios de estado, evitando duplicar puntos/stock. `aplicarTransicionEstado` ya no desreferencia `venta.getCliente()` sin null-check (ventas huérfanas). `ClienteService.calcularPuntosPorMonto` devuelve 0 si `pesosPorPunto <= 0` o es NaN/infinito.
- [x] **Tests:** nuevo `SecurityDataIntegrityIntegrationTest` (H2, `@ActiveProfiles("test")`) cubre escalada de rol en registro, intento de apropiación vía `idCliente`, endpoints ADMIN (403/201), checkout forjado (`Pagada`/descuento ignorados) y sobreventa por líneas duplicadas + atomicidad del stock. Se actualizaron `AuthServiceTest`, `AuthControllerTest`, `VentaServiceTest`, `VentaServiceMercadoPagoTest` y `ClienteServiceTest`.
- **Suite Verificada:** 490 tests Maven pasando (`0 failures, 0 errors`) sobre `jdbc:h2:mem:testdb`, 12 tests Node pasando y `node --check` OK en `app.js` y `modal_pago.js`.

## Actualización Anterior: Fix “Ver mi pedido (Mi Perfil)” tras Mercado Pago + Regla de Respuesta Concisa

- [x] **Causa del bug:** al volver de Mercado Pago, la landing seguía visible (`z-index: 5000`) y el modal de Mi Perfil (`z-index: 3000`) quedaba detrás; parecía que el botón llevaba a Home. En efectivo/transferencia la landing ya estaba oculta, por eso funcionaba.
- [x] **Fix:** la acción “Ver mi pedido (Mi Perfil)” ahora ejecuta `mostrarLandingPage(false)` antes de `abrirModalMiPerfil()`. Además, `abrirModalMiPerfil()` oculta la landing por sí misma, cubriendo cualquier punto de entrada.
- [x] **Cobertura:** nuevo test Node que verifica que la confirmación post-compra y `abrirModalMiPerfil` fuerzan la vista de perfil por encima de la landing.
- [x] **AGENTS.md:** se agregó la regla de respuesta concisa en inglés, máximo 5–6 viñetas, sin omitir análisis profundo ni ejecución de tests. `constitution.md` no se modificó.
- **Suite Verificada:** 472 tests Maven pasando (`0 failures, 0 errors`), 12 tests Node pasando y `node --check` OK.

## Actualización Anterior: Restauración del Logo Original + Confirmación Post-Compra

- [x] **Logo original restaurado:** se revirtió `src/main/resources/static/images/logosintaxis.png` al PNG original del repositorio y se eliminó el SVG generado. `index.html` volvió a usar el PNG en todas las variantes y favicon, con `object-fit: contain`, `border-radius: 50%` y glow sutil existente.
- [x] **Confirmación post-compra:** nuevo modal reutilizable `mostrarConfirmacionCompra` con las acciones “Ver mi pedido (Mi Perfil)”, “Seguir comprando” y “Cerrar sesión”. Se muestra tras compras en efectivo, transferencia y retorno de Mercado Pago; no se cierra la sesión automáticamente.
- [x] **Flujo Mercado Pago:** al volver del checkout, se consulta el estado real y se abre el modal con el resultado (`Pagada`, pendiente o fallida), en lugar de un `alert` genérico o quedar en la home.
- [x] **Tests frontend:** `checkout-flow.test.js` ahora verifica que la compra offline abre la confirmación post-compra con el ID de venta correcto.
- **Suite Verificada:** 472 tests Maven pasando (`0 failures, 0 errors`), 11 tests Node pasando y `node --check` OK.

## Actualización Anterior: Fix 403 del Checkout Simulado + Logo Vectorial Plano

- [x] **403 corregido:** `SecurityConfig` ahora permite públicamente `/simulated-checkout.html`. El JWT vive en `localStorage`, por lo que una navegación directa a un HTML no envía `Authorization`; sin esta excepción, Spring Security respondía `403` antes de cargar la pantalla de simulación. La API `/api/pagos/simulado/**` sigue exigiendo JWT y la simulación sigue deshabilitada por defecto.
- [x] **Test de regresión:** `SecurityConfigTest.shouldAllowPublicAccessToSimulatedCheckoutPage` verifica que la página estática de simulación responda `200` sin autenticación.
- [x] **Logo vectorial:** se creó `src/main/resources/static/images/logosintaxis.svg` como ilustración plana, sin reflejos ni textura fotográfica. Mantiene el diseño circular, texto curvo `TERRA HSA` / `CELULARES - ACCESORIOS` y mapamundi simplificado.
- [x] **PNG derivado:** se regeneró `logosintaxis.png` a 1024×1024 RGBA con fondo transparente, renderizado desde el SVG. Se actualizaron todas las referencias de `index.html` al SVG y se agregó como favicon.
- **Suite Verificada:** 472 tests Maven pasando (`0 failures, 0 errors`) sobre `jdbc:h2:mem:testdb`, 11 tests Node pasando y `node --check` OK.

## Actualización Anterior: Modo Simulación Local de Mercado Pago + Compensación de Ventas

- [x] **Modo local seguro y explícito:** nueva propiedad `mercadopago.simulation.enabled` / `MP_SIMULATION_ENABLED` (default `false`). Con `true`, `SdkMercadoPagoGateway` devuelve una preferencia simulada `SIM-PREF-{id}` que redirige a `simulated-checkout.html`; con `false`, el flujo real de Checkout Pro queda intacto.
- [x] **Checkout simulado:** nueva pantalla `static/simulated-checkout.html` con acciones “Simular pago aprobado” y “Simular pago rechazado”. Usa `/api/pagos/simulado/{idVenta}/aprobar|rechazar`, disponibles solo si la simulación está habilitada.
- [x] **Misma máquina de estados:** la simulación llama a `VentaService.aplicarResultadoPago`, por lo que aprobado suma puntos, rechazado devuelve stock y se respetan las reglas de idempotencia/webhooks. No se inventan estados locales.
- [x] **Preflight y compensación:** nuevo `GET /api/pagos/estado` indica `configurado`/`simulacion`. El frontend lo consulta antes de crear una venta online. Si la preferencia falla después de crear la venta, `MercadoPagoController` cancela automáticamente la venta para liberar stock.
- [x] **Configuración local:** `.env` local quedó con `MP_SIMULATION_ENABLED=true` y URLs locales; las credenciales reales (`TEST-...` / `APP_USR-...`) siguen comentadas y nunca se hardcodean.
- [x] **Tests nuevos/actualizados:** pruebas de simulación habilitada/deshabilitada, simulación usando la máquina de estados, compensación de venta pendiente, estado de configuración y checkout local del gateway. Los tests mantienen `MP_SIMULATION_ENABLED=false` y el gateway mockeado.
- **Suite Verificada:** 471 tests Maven pasando (`0 failures, 0 errors`) sobre `jdbc:h2:mem:testdb`, 11 tests Node pasando y `node --check` OK en `app.js`, `modal_pago.js` y `simulated-checkout.html`.

## Actualización Anterior: Corrección de Regresiones del Checkout (POST /api/ventas) y Migración Segura de `puntos_otorgados`

- [x] **Auditoría del flujo real de compra:** se revisaron `app.js` (`procesarCompraConMetodo`), `modal_pago.js`, `SecurityConfig`, `VentaController`, `VentaService` y el historial de los últimos cambios. El frontend envía `metodoPago`, `estado` y `detalles` con `Authorization: Bearer <token>`; no existe ningún `confirmPassword` en el código actual, por lo que no había un campo obligatorio omitido. `SecurityConfig` ya permitía `POST /api/ventas` a `ROLE_CLIENTE`, `ROLE_ADMIN` y `ROLE_EMPLEADO`, y `VentaService` resuelve el cliente desde el JWT para `ROLE_CLIENTE`.
- [x] **Compatibilidad con payloads legacy de step-up:** `VentaRequestDTO` ahora ignora propiedades desconocidas (`@JsonIgnoreProperties(ignoreUnknown = true)`), de modo que un frontend cacheado que todavía envíe `confirmPassword` no rompe el checkout con un error de deserialización.
- [x] **CORS/preflight:** `SecurityConfig` permite `OPTIONS` a nivel global y lo declara en `allowedMethods`, evitando que un preflight CORS con `Authorization` derive en `403 Forbidden`.
- [x] **Ruta POST de ventas:** el matcher de seguridad autoriza explícitamente `/api/ventas` y `/api/ventas/` para los roles de tienda y backoffice.
- [x] **Migración segura en PostgreSQL:** `Venta.puntosOtorgados` y `Venta.stockRestaurado` ahora usan `@Column(nullable = false, columnDefinition = "boolean default false")` y se inicializan en `false` en Java. Con `ddl-auto=update`, PostgreSQL agrega las columnas con `DEFAULT false`, completando las filas históricas sin el error `column "puntos_otorgados" contains null values`.
- [x] **Tests de regresión backend:** nuevo `VentaCheckoutFlowIntegrationTest` (H2, perfil `test`, JWT real) reproduce registro/login de `ROLE_CLIENTE` → payload exacto de `procesarCompraConMetodo` → `POST /api/ventas` para Efectivo y Mercado Pago, verifica la vinculación al cliente autenticado, bloquea compras anónimas con 403 y tolera un `confirmPassword` legacy. `VentaTest` valida los defaults seguros y el `columnDefinition` de ambas columnas.
- [x] **Test de regresión frontend:** nuevo `src/test/js/checkout-flow.test.js` ejecuta la función real `procesarCompraConMetodo` de `app.js` y verifica el `POST /api/ventas` con `Authorization: Bearer`, payload canónico (sin `idCliente` ni `confirmPassword`), vaciado del carrito y derivación online a Mercado Pago.
- **Suite Verificada:** 464 tests Maven pasando (`0 failures, 0 errors`) sobre `jdbc:h2:mem:testdb`, 11 tests Node pasando y `node --check` OK en `app.js` y `modal_pago.js`.

## Actualización Anterior: Integración Real de Mercado Pago Checkout Pro + Webhook Firmado

- [x] **SDK oficial y configuración:** se agregó `com.mercadopago:sdk-java:3.7.0`. `application.yml` ahora define `mercadopago.access.token`, `public.key`, `webhook.secret`, `notification.url`, `frontend.base-url`, `statement.descriptor` y `currency`, todos por variables de entorno (`MP_ACCESS_TOKEN`, `MP_PUBLIC_KEY`, `MP_WEBHOOK_SECRET`, `MP_NOTIFICATION_URL`, `FRONTEND_BASE_URL`, `MP_STATEMENT_DESCRIPTOR`, `MP_CURRENCY`). Sandbox usa `TEST-...`; producción `APP_USR-...`.
- [x] **Gateway mockeable:** nuevo `MercadoPagoGateway` + `SdkMercadoPagoGateway` (`PreferenceClient` / `PaymentClient`). `MercadoPagoSignatureValidator` + `SdkMercadoPagoSignatureValidator` envuelven `WebhookSignatureValidator`. Los tests mockean ambos y nunca abren conexiones reales.
- [x] **Preferencias reales:** `MercadoPagoService.crearPreferencia` construye ítems desde `Venta.detalles` y precios persistidos, usa `external_reference = SINTAXIS-{idVenta}`, `notification_url`, `back_urls`, `auto_return`, moneda y statement descriptor. Si hay descuento, usa un ítem resumen para que el monto coincida exactamente con el total. Reutiliza preferencias pendientes y valida que el cliente autenticado sea dueño de la venta (ADMIN/EMPLEADO pueden asistir).
- [x] **Webhook firmado:** `POST /api/webhooks/mercadopago` es público pero exige `x-signature` válido. `MercadoPagoWebhookService` consulta el pago server-side (`GET /v1/payments/{id}`) y nunca confía en el body o en parámetros del navegador.
- [x] **Estados e idempotencia:** se agregaron `mpPreferenceId`, `mpInitPoint`, `mpSandboxInitPoint`, `mpPaymentId`, `mpStatus`, `mpStatusDetail`, `puntosOtorgados` y `stockRestaurado` a `Venta`. Mapeo: approved/processed→Pagada; pending/in_process/processing/authorized→Pendiente; rejected/failed→Rechazada; cancelled/canceled→Cancelada; refunded→Reembolsada; charged_back→Contracargo. Webhooks duplicados o fuera de orden no duplican puntos, stock ni cobros; se valida el monto contra el total server-side.
- [x] **Flujos separados:** `MERCADO_PAGO_CREDITO`, `MERCADO_PAGO_DEBITO` y `MERCADO_PAGO_QR` usan Checkout Pro y redirigen a `init_point`/`sandbox_init_point`. `EFECTIVO` y `TRANSFERENCIA` conservan el flujo offline con venta `Pendiente` confirmada manualmente por Admin/Empleado.
- [x] **Frontend sin datos de tarjeta:** se eliminaron por completo los campos de número de tarjeta, CVV, vencimiento y titular. Los métodos online muestran un aviso y redirigen a Mercado Pago. Al volver, la tienda consulta el estado real de la venta y nunca marca pagos desde el navegador. Se agregaron badge/opciones para Rechazada, Reembolsada y Contracargo en el panel admin.
- [x] **Seguridad:** `/api/pagos/**` exige `ROLE_CLIENTE`, `ROLE_ADMIN` o `ROLE_EMPLEADO`; el webhook está permitido sin JWT pero protegido por firma. Se mantiene el aislamiento H2 (`@ActiveProfiles("test")`) y BCrypt.
- [x] **Tests:** nuevos `MercadoPagoServiceTest`, `MercadoPagoWebhookServiceTest`, `MercadoPagoWebhookControllerTest`, `VentaServiceMercadoPagoTest`, `SdkMercadoPagoGatewayTest` y `SdkMercadoPagoSignatureValidatorTest`, todos sin red: gateway/validator mockeados y firma HMAC validada localmente. Se actualizaron tests de `VentaService` por la idempotencia de puntos/stock.
- **Suite Verificada:** 459 tests Maven pasando (`0 failures, 0 errors`) sobre `jdbc:h2:mem:testdb`, 8 tests Node pasando y `node --check` OK en `app.js` y `modal_pago.js`.

## Actualización Anterior: Endurecimiento de Seguridad en Testing — Aislamiento Total de PostgreSQL (H2)

- [x] **Aislamiento H2 estricto:** `src/test/resources/application-test.yml` usa `jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`, `org.h2.Driver` y `spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect` para sobrescribir el dialecto PostgreSQL de `application.yml`. La suite nunca se conecta ni modifica PostgreSQL.
- [x] **Perfil `test` obligatorio:** las 39 clases Java de test existentes más la nueva guardia declaran `@ActiveProfiles("test")`. `mvn test` arranca siempre con el perfil `test` y datasource H2.
- [x] **Guardia anti-regresión:** nuevo `TestDatabaseIsolationTest` (`@SpringBootTest`, `@ActiveProfiles("test")`) verifica que el perfil activo sea `test` y que la URL JDBC real empiece con `jdbc:h2:mem:testdb` y no contenga `postgresql`.
- [x] **Sin admin de prueba en producción:** `DataInitializer` quedó anotado con `@Profile("!test")`; no se ejecuta en tests y sus credenciales siguen viniendo exclusivamente de `${ADMIN_EMAIL}` / `${ADMIN_PASSWORD}`. No se crean usuarios admin/customer de prueba en PostgreSQL ni en `src/main`.
- [x] **Auditoría de secretos en `src/main`:** no se encontraron credenciales, passwords, tokens ni API keys hardcodeadas. Los únicos emails detectados son ejemplos de Swagger en DTOs. JWT, DB, admin, Mercado Pago y upload se resuelven por variables de entorno o placeholders `${...}`.
- [x] **Documentación de seguridad:** `AGENTS.md` y `docs/constitution.md` incorporan reglas explícitas: PostgreSQL solo dev/producción; tests y verificaciones de IA siempre en H2 con `@ActiveProfiles("test")`; datos temporales solo en scope de test; secretos fuera del código; verificación de navegador únicamente en `http://localhost:8080` con sesión aislada/incógnito.
- [x] **Chequeo de seguridad:** se confirmó `BCryptPasswordEncoder`, protección por roles (`ROLE_ADMIN` vs `ROLE_CLIENTE`, más `ROLE_EMPLEADO` en backoffice) y placeholders de entorno intactos.
- **Suite Verificada:** 437 tests Maven pasando (`0 failures, 0 errors`), con todas las conexiones registradas contra `jdbc:h2:mem:testdb` (`BUILD SUCCESS`).

## Actualización Anterior: Subcategorías (Marcas) para Celulares — Paridad con Accesorios

- [x] **Modelo y datos:** `Celular` ahora tiene `@ManyToOne Subcategoria subcategoria` (`id_subcategoria`, nullable) para no invalidar teléfonos existentes. `Subcategoria` suma `tipo` (`CELULAR` / `ACCESORIO`, nullable); las filas históricas sin tipo se interpretan como `ACCESORIO` por compatibilidad.
- [x] **Repositorios y orden:** `CelularRepository` incorpora `findBySubcategoriaIdSubcategoria`, `countBySubcategoriaIdSubcategoria` y `findAllOrderedBySubcategoriaNombre` con orden portable `subcategoria.nombre ASC NULLS LAST + idProducto DESC` (CASO explícito para nulos). `SubcategoriaRepository` agrega búsquedas por tipo incluyendo subcategorías históricas nulas para accesorios.
- [x] **Servicios y DTOs:** `CelularRequestDTO` / `CelularResponseDTO` incluyen `subcategoriaId` y `subcategoriaNombre`; `CelularService` resuelve y valida la subcategoría (debe ser de tipo `CELULAR`, salvo históricas nulas), ordena/listar y filtra por `subcategoriaId` en `/api/celulares/buscar`. `AccesorioService` rechaza asignar una subcategoría de tipo `CELULAR` a un accesorio.
- [x] **Subcategorías CRUD:** `SubcategoriaService` crea/edita/lista por tipo y al eliminar desvincula tanto accesorios como celulares. Reclasificar una subcategoría entre tipos se bloquea si aún tiene productos del tipo anterior. El endpoint `GET /api/subcategorias` acepta `?tipo=CELULAR|ACCESORIO`.
- [x] **Panel Admin:** el modal de Subcategorías permite elegir tipo y muestra columnas Tipo/Productos; el formulario de Nuevo/Editar Producto muestra el selector `formSubcategoriaCelular` solo para Celulares (poblado únicamente con subcategorías CELULAR) y persiste `subcategoriaId`. La tabla de productos muestra la subcategoría asignada también para celulares.
- [x] **Storefront:** las píldoras de subcategoría ahora funcionan tanto en Celulares como en Accesorios, con etiqueta y filtrado por tipo; las tarjetas y el modal de detalle muestran el badge de la marca/subcategoría del celular. El orden del catálogo usa la misma agrupación por subcategoría + ID DESC.
- [x] **Tests:** nuevos tests de repositorio (asignación, filtro, orden con nulos al final), servicio (crear subcategoría CELULAR, asignar a teléfono, rechazar tipos incompatibles, desvincular al eliminar), integración H2 (`CelularSubcategoriaIntegrationTest`: crear → asignar → listar → filtrar) y controlador (`subcategoriaId`).
- [x] **Verificación UI real:** con una instancia aislada H2 se creó la subcategoría CELULAR “Samsung”, se registró un Galaxy S24 Ultra asignado, se vio la subcategoría en la tabla admin y en la tarjeta, y se confirmó el filtro “Samsung” en la pestaña Celulares; la pestaña Accesorios no mostró esa píldora.
- **Suite Verificada:** 436 tests Maven pasando (`0 failures, 0 errors`), 8 tests Node pasando y `node --check` OK sobre `app.js`.

## Actualización Anterior: Experiencia de Producto — Tarjetas sin Recorte y Vista Rápida con Zoom

- [x] **Tarjetas de producto (`styles.css`):** `.product-card-img-container` ahora usa proporción estable `4 / 3`, padding limpio, fondo oscuro con brillo radial sutil y `.product-card-img` con `object-fit: contain`, por lo que celulares y accesorios se muestran completos y nunca recortados. Se mantiene una animación de zoom muy leve al hacer hover.
- [x] **Vista de detalle pública (`app.js` / `index.html`):** `abrirModalDetalleProducto` dejó de exigir login. Cualquier visitante (logueado o no) puede abrir el modal haciendo clic en la tarjeta, imagen o título del producto. El modal se rediseñó con clases CSS (`.product-detail-modal`, `.product-detail-dialog`, `.product-detail-body`) y es responsive (2 columnas en desktop, 1 columna en mobile).
- [x] **Galería y zoom interactivo:** se agregó un visor grande con `object-fit: contain` y zoom hover `scale(1.8)` que sigue la posición del cursor mediante `transform-origin`. En pantallas táctiles se implementó tap-to-zoom con toggle. `obtenerImagenesProducto` soporta `imagenUrl` y, a futuro, arreglos `imagenes` / `imagenesUrls` / `galeria`, mostrando una tira de miniaturas clickeables cuando hay más de una imagen.
- [x] **Información completa:** el modal muestra marca, badge de categoría/subcategoría, nombre, descripción completa sin truncar, estado y cantidad de stock, precio formateado, ficha técnica y botón "Agregar al carrito".
- [x] **Regla login-before-cart intacta:** el botón del modal llama a `agregarAlCarrito`, que sigue exigiendo `ROLE_CLIENTE`. Sin sesión se abre el Login/Registro y la acción pendiente se reanuda tras autenticarse; `agregarAlCarrito` ahora devuelve booleano para feedback interno. El modal de detalle usa `z-index` inferior al de login para que este último siempre quede visible.
- [x] **Cierre accesible:** se cierra con botón, tecla `Escape` o clic en el fondo; al abrir se bloquea el scroll del body y se restaura al cerrar.
- **Suite Verificada:** 420 tests Maven pasando (`0 failures, 0 errors`), 8 tests Node pasando y `node --check` OK sobre `app.js`.

## Actualización Anterior: Cierre de Sesión Automático por Inactividad (5 minutos) y Tokens Expirados

- [x] **Backend (`JwtAuthFilter`):** `doFilterInternal` ahora envuelve la extracción/validación del token en `try/catch`. Un `ExpiredJwtException`, `MalformedJwtException`, firma inválida u otro `JwtException`/`IllegalArgumentException` limpia el `SecurityContext` y responde `401 Unauthorized` con JSON (`{"error": "...", "status": 401}`) en lugar de derivar en un `500`. Un `UsernameNotFoundException` (usuario eliminado/desactivado) también responde `401`. Se eliminaron los `System.out.println` de depuración.
- [x] **Backend (`JwtService`):** `esTokenValido` captura `JwtException`/`IllegalArgumentException` y devuelve `false` para tokens expirados o malformados, evitando excepciones propagadas.
- [x] **Frontend (`app.js`) — temporizador de inactividad:** se centralizaron las constantes `IDLE_TIME_MS` (4:30), `COUNTDOWN_TIME_S` (30) y `TOTAL_IDLE_TIME_MS` (5 min exactos) y la lista `INACTIVITY_EVENTS` (`mousemove`, `keydown`, `click`, `scroll`, `touchstart`, `input`). Se registran además `visibilitychange` y `focus` para detectar el retorno tras suspensión del navegador; si al volver ya pasaron 5 minutos reales, se cierra la sesión de inmediato. `registrarActividadUsuario` ignora la actividad mientras el modal de advertencia está abierto y valida el tiempo real transcurrido antes de reiniciar el ciclo.
- [x] **Frontend — logout por inactividad:** `cerrarSesionPorInactividad()` elimina `sintaxis_token`, `sintaxis_rol`, `sintaxis_email` y `sintaxis_idCliente`, vacía el carrito (`vaciarCarrito()`), cancela la acción pendiente, actualiza la UI, cierra los modales de admin/perfil, muestra el aviso `⚠️ Sesión cerrada automáticamente por 5 minutos de inactividad.` y **revoca el token en el backend** con `POST /api/auth/logout` (`keepalive: true`) para que quede en la blacklist.
- [x] **Frontend — fugas de listeners:** `detenerTemporizadorInactividad()` ahora elimina todos los listeners de actividad, `visibilitychange` y `focus`, además de limpiar `timeout`/`interval`, evitando handlers duplicados y ejecuciones fantasma.
- [x] **Frontend — manejo global de 401:** se instaló un interceptor sobre `window.fetch` que, ante un `401` en cualquier endpoint protegido (excluyendo `login`, `register`, `forgot-password`, `reset-password` y `logout`), limpia la sesión local, vacía el carrito, detiene el temporizador y muestra `⚠️ Tu sesión expiró. Iniciá sesión nuevamente.`. Los flujos de admin/clientes/ventas distinguen ahora `401` (sesión expirada, ya gestionada) de `403` (permisos insuficientes).
- [x] **Tests backend:** `JwtAuthFilterTest` suma casos de token expirado, malformado y usuario inexistente (los tres responden `401` sin continuar la cadena); `JwtServiceTest` suma token expirado y token malformado (`esTokenValido == false`).
- [x] **Tests frontend (Node):** nuevo `src/test/js/session-timeout.test.js` que extrae los bloques reales de `app.js` y verifica con timers simulados: total de 5 minutos, listeners registrados, reinicio por actividad, logout con limpieza total + revocación del token, suspensión del navegador, botón "Continuar Trabajando", remoción de listeners y el interceptor `401`. Se ejecuta con `node --test src/test/js/session-timeout.test.js` (8 tests).
- [x] **Limpieza:** `inactivity_js_snippet.js` (no cargado por `index.html`) se redujo a una nota de referencia que apunta a `app.js` como única fuente de verdad, para evitar que una copia desactualizada reintroduzca los bugs corregidos.
- **Suite Verificada:** 420 tests Maven pasando (`0 failures, 0 errors`), 8 tests Node pasando y `node --check` OK sobre `app.js`.

## Actualización Anterior: Orden Compuesto de Accesorios (Subcategoría ASC + ID DESC)

- [x] **Backend (`AccesorioRepository` / `AccesorioService`):** se agregó la consulta `findAllOrderedBySubcategoriaNombre` (versiones paginada y de lista) con orden `CASE WHEN subcategoria IS NULL THEN 1 ELSE 0 END, subcategoria.nombre ASC, idProducto DESC`. Los accesorios quedan agrupados por subcategoría y, dentro de cada grupo, los más nuevos primero; los que no tienen subcategoría quedan al final sin lanzar `NullPointerException`.
- [x] **Servicio:** `listarTodos` descarta el orden por defecto (`nombre`) y usa el orden compuesto; `buscarConFiltros` aplica el mismo criterio (`subcategoria.nombre ASC`, `idProducto DESC`) al paginar.
- [x] **Frontend (`app.js`):** se agregó el helper `ordenarAccesorios` (subcategoría ASC, ID DESC, sin subcategoría al final). Se aplica al cargar `/api/accesorios`, por lo que la tienda agrupa con ese orden, y también en `renderizarTablaAdmin` para la sección Accesorios del panel.
- [x] **Tests:** tests de repositorio que verifican el agrupamiento por subcategoría, el orden descendente por ID dentro del grupo y el NULLS LAST; tests de servicio actualizados para la consulta ordenada.
- **Suite Verificada:** 415 tests pasando (`0 failures, 0 errors`) y `node --check` OK sobre `app.js`.

## Actualización Anterior: Orden Descendente de Usuarios en el Panel Admin

- [x] **Backend (`UsuarioRepository` / `AuthService`):** `GET /api/auth/usuarios` ahora usa `findAllByOrderByIdUsuarioDesc()`, devolviendo los usuarios del ID más alto al más bajo (los más nuevos primero), con el mismo criterio descendente que Ventas y Clientes.
- [x] **Frontend (`app.js`):** `renderizarTablaUsuarios` ordena una copia por `idUsuario` descendente antes de renderizar, garantizando el orden incluso si el endpoint devolviera otro orden. Tras crear un usuario, `cargarUsuariosAdmin()` recarga la tabla y el nuevo registro aparece arriba.
- [x] **Tests:** nuevo test de repositorio que verifica orden descendente y que el último usuario creado quede primero; test de servicio para `listarUsuarios` que confirma el orden y el mapeo a DTO.
- **Suite Verificada:** 412 tests pasando (`0 failures, 0 errors`) y `node --check` OK sobre `app.js`.

## Actualización Anterior: Orden Descendente de Clientes en el Panel Admin

- [x] **Backend (`ClienteRepository` / `ClienteService`):** `GET /api/clientes` ahora usa `findByActivoTrueOrderByIdClienteDesc()`, devolviendo los clientes activos del ID más alto al más bajo (los más nuevos primero), con el mismo criterio descendente que la sección Ventas.
- [x] **Frontend (`app.js`):** `renderizarTablaClientes` ordena una copia por `idCliente` descendente antes de renderizar, garantizando el orden incluso si el endpoint devolviera otro orden. Tras crear un cliente, `cargarClientesAdmin()` recarga la tabla y el nuevo registro aparece arriba.
- [x] **Tests:** nuevo test de repositorio que verifica orden descendente, exclusión de clientes inactivos y que el último cliente creado quede primero; tests de servicio actualizados para usar la consulta ordenada.
- **Suite Verificada:** 410 tests pasando (`0 failures, 0 errors`) y `node --check` OK sobre `app.js`.

## Actualización Previa: Simplificación del Flujo de Transferencia Bancaria (sin comprobante)

- [x] **Frontend (`modal_pago.js`):** se eliminó el campo opcional "Nro. de Comprobante / Operación" del paso de Transferencia Bancaria.
- **Instrucciones intactas:** se mantienen los datos de destino (CBU/CVU, Alias y Titular), los campos opcionales de CBU/Alias de origen y el botón "Confirmar y Pagar" con el mismo comportamiento.
- **Payload intacto:** `confirmarPagoConDatos` no leía `payTransferRef`; el `POST /api/ventas` sigue enviando únicamente `metodoPago`, `estado` y `detalles`, sin valores `undefined` ni cambios en validaciones backend.
- **Suite Verificada:** 409 tests pasando (`0 failures, 0 errors`) y `node --check` OK sobre `modal_pago.js`.

## Actualización Histórica: Blindaje contra Emails Duplicados y `NonUniqueResultException`

- [x] **Normalización y validación estricta de emails en registro (`AuthService` / `ClienteService`):**
  - `AuthService.register` normaliza el email con `trim().toLowerCase(Locale.ROOT)` antes de comparar y persistir, y rechaza duplicados consultando `UsuarioRepository` y `ClienteRepository` con un mensaje único: `"El email ya está registrado"` (HTTP 409).
  - `ClienteService.guardar` aplica la misma normalización y rechaza el alta si el email pertenece a un cliente activo o a un usuario existente. Si existe un cliente inactivo (borrado lógico), se conserva la re-alta segura sin crear filas duplicadas.
  - El caso de asociación intencional de un cliente existente mediante `idCliente` no se bloquea por su propio email.
- [x] **Constraint de base de datos (`Usuario`):** el campo `email` ahora es `@Column(unique = true, nullable = false)`, impidiendo duplicados a nivel de esquema.
- [x] **Búsquedas deterministas y case-insensitive (`UsuarioRepository` / `ClienteRepository`):**
  - `findByEmail` delega en `findFirstByEmailIgnoreCaseOrderByIdUsuarioDesc`, por lo que la autenticación ya no lanza `NonUniqueResultException` si quedaran filas históricas duplicadas.
  - `existsByEmail` y las búsquedas de clientes ignoran mayúsculas/minúsculas y priorizan al cliente activo más reciente.
- [x] **Pago QR verificado (`VentaService` / `modal_pago.js`):** cualquier alias de QR (`QR`, `PAGO_QR`, `BILLETERA_QR`, etc.) se normaliza a `MERCADO_PAGO_QR`; la venta queda vinculada al cliente autenticado y visible tanto en Ventas como en el historial de su perfil.
- [x] **Tests agregados:** rechazo de email duplicado en usuario y en cliente, normalización de emails, constraint único en H2, lookup case-insensitive y persistencia/visibilidad de ventas QR.
- **Suite Verificada:** 409 tests pasando (`0 failures, 0 errors`).
- **Nota operativa:** si la base existente ya contiene emails duplicados en `usuario`, conviene limpiarlos antes de reiniciar para que Hibernate pueda aplicar el constraint único. La búsqueda determinista evita que la autenticación falle mientras se realiza esa limpieza.

## Registro Histórico: Corrección de Persistencia y Normalización para Pago con QR (`MERCADO_PAGO_QR`)

- [x] **Corrección de Bug de Pago con QR (`MERCADO_PAGO_QR`):**
  - **Backend (`VentaService.java`):** Incorporación de normalización robusta de `metodoPago` en `guardar()` para garantizar que cualquier variante o short-code asociado a QR (`"QR"`, `"PAGO_QR"`, etc.) se mapee correctamente y se persista como `"MERCADO_PAGO_QR"`, vinculado de forma inquebrantable al perfil del cliente autenticado (`ROLE_CLIENTE`).
  - **Frontend (`app.js` / `modal_pago.js`):** Sincronización y normalización de `metodoFinal` en `procesarCompraConMetodo` y expansión de `formatearMetodoPago` para reconocer `"MERCADO_PAGO_QR"`, `"QR"`, y `"PAGO_QR"`, asegurando que las ventas realizadas con QR aparezcan correctamente tanto en la tabla de Ventas del panel de administración como en el historial de compras del perfil del cliente.
  - **Testing:** Se agregó un test unitario dedicado en `VentaServiceTest.java` (`guardar_ShouldPersistQrPayment_WhenRoleCliente`) para verificar la persistencia y asociación correcta de las compras por QR bajo el rol `ROLE_CLIENTE`.
  - **Suite Verificada:** 399 tests pasando exitosamente (`0 failures, 0 errors`).

- [x] **Regla de negocio implementada y documentada:** registro/login como `ROLE_CLIENTE` → producto/carrito → pago. El checkout de invitados quedó estrictamente prohibido en `docs/constitution.md`, `AGENTS.md` y la UI.
- **Backend (`VentaService`):** se eliminó por completo la creación inline de clientes invitados. `ROLE_CLIENTE` siempre usa su propio perfil activo (ignora `idCliente` del payload); `ADMIN/EMPLEADO` deben indicar un `idCliente` existente y activo para ventas de backoffice; una petición sin rol se rechaza de forma defensiva.
- **Seguridad (`SecurityConfig`):** `POST /api/ventas` dejó de ser público y ahora exige `ROLE_CLIENTE`, `ROLE_ADMIN` o `ROLE_EMPLEADO`. La gestión de `/api/clientes/**` sigue reservada a `ADMIN` para no romper los tests de seguridad existentes.
- **Frontend (`app.js` / `modal_pago.js`):** producto, agregar al carrito, abrir carrito y finalizar compra se bloquean sin sesión `ROLE_CLIENTE`; se abre el login/registro y la acción se reanuda automáticamente tras autenticarse. Se eliminaron `mostrarModalRegistroInvitado`, `cerrarModalRegistroInvitado` y `enviarRegistroInvitado`.
- **Higiene de sesión:** `cerrarSesion`, `limpiarSesionLocal`, cierre por inactividad y expiración 401/403 vacían el carrito y eliminan `sintaxis_carrito` de `localStorage`. Al cargar sin sesión de cliente también se purga cualquier carrito heredado.
- **Pagos:** los cinco métodos (`EFECTIVO`, `MERCADO_PAGO_CREDITO`, `MERCADO_PAGO_DEBITO`, `MERCADO_PAGO_TRANSFERENCIA`, `MERCADO_PAGO_QR`) comparten el flujo autenticado y quedaron cubiertos por test.
- **Tests:** suite completa verificada con **398 tests, 0 failures, 0 errors**. Se actualizaron los tests de `VentaService` (sin invitados) y se agregaron pruebas de seguridad para `POST /api/ventas`.

## Backend (Completado y Estable)
- Entidades creadas: `Producto` (abstracta), `Celular`, `Accesorio`, `Usuario`, `Venta`, `Subcategoria`.
- Relación `@ManyToOne` robusta implementada entre `Accesorio` y `Subcategoria` basada en ID (`subcategoriaId`), asegurando persistencia limpia y DTOs de respuesta con el nombre de subcategoría asociado.
- Endpoints funcionales: `/api/celulares`, `/api/accesorios`, `/api/subcategorias` (GET público, POST protegido para ADMIN/EMPLEADO).
- Seguridad implementada con JWT y roles (ADMIN, EMPLEADO).
- Configuración de CORS y SecurityConfig ajustada para permitir archivos estáticos.
- 391 tests pasando correctamente (JUnit 5 + Mockito).

## Frontend (Completado y Actualizado)
- [x] Estructura base en `src/main/resources/static/index.html` con diseño oscuro "Kyū" (Dark Mode con acentos cyan y rosa neón).
- [x] Consumo de API con `Promise.all()` para `/api/celulares` y `/api/accesorios`.
- [x] Pestañas dedicadas en el catálogo principal para **"Todos"**, **"Celulares"** y **"Accesorios"**.
- [x] Subcategorías dinámicas para **Accesorios** con filtrado en cliente sin peticiones extra al backend.
- [x] Carrito de compras persistente en `localStorage`.
- [x] Autenticación JWT y ocultamiento estricto del botón de Panel Admin para clientes / usuarios no logueados.
- [x] **Panel de Administración avanzado:** Pestañas para Productos, Usuarios, Ventas, Clientes y Subcategorías.
- [x] **Verificación y Depuración de Carga de Perfil de Cliente e Historial de Ventas en `app.js`:** Verificación de la función `abrirModalMiPerfil()` bound correctamente al botón "Mi Perfil" en la interfaz (`onclick="abrirModalMiPerfil()"`), incorporando un `console.log` de confirmación de ejecución que invoca correctamente el endpoint `/api/clientes/mi-perfil` (y `/api/auth/perfil` para administradores/empleados) sin tocar el backend.
- [x] **Detalle Rápido / Vista Modal del Producto (Punto 2).**
- [x] **Filtros de Ordenamiento Avanzado y Control Estricto de Stock (Agotados / Críticos).**
- [x] **Flujo Completo de Checkout Interactivo y Mejoras UX de Pago:**
   - **Formateo Automático de Tarjetas y CBU:** Inserción automática de espacios cada 4 dígitos en tarjetas, formato `MM/AA` en vencimiento y validación de los 22 dígitos en CBU/CVU de origen y CBU de tarjeta de débito.
   - **Limpieza de Nomenclatura en Métodos de Pago:** Eliminación de la mención exclusiva a "Mercado Pago" en las tarjetas de crédito, débito y transferencias, transformándolas en opciones bancarias / generales estándar, y reubicando a Mercado Pago como una opción específica dentro de "Billetera Digital / QR".
   - **CBU de 22 dígitos y Alias Bancario Opcional:** Incorporación de campos estándar para CBU/CVU de 22 dígitos y Alias en el flujo de Tarjeta de Débito (Mercado Pago).
   - **Botón Volver Corregido:** Navegación fluida hacia el selector principal de métodos de pago (`mostrarModalPago()`) con flecha `← Volver`.
   - **Planes de Cuotas Ampliados:** Selector ampliado de cuotas para tarjetas de crédito (1, 3, 6, 9, 12, 18 y 24 cuotas).
   - **[SUPERADO] Registro Post-Compra para Invitados:** Este flujo fue eliminado. Ahora la compra exige registro/login previo con `ROLE_CLIENTE`; no se crean clientes invitados ni se muestra el modal posterior al pago.
   - **Optimización del Flujo de Pago en Efectivo y Tarjetas:** Eliminación del campo innecesario de cálculo de vuelto en efectivo para agilizar el retiro en tienda, y personalización de la confirmación de compra con la franquicia de tarjeta seleccionada (Visa, Mastercard, etc.).
     - **Asociación Automática de Ventas al Perfil del Cliente:** Optimización en `VentaService` para resolver automáticamente el cliente autenticado desde el contexto de seguridad JWT si `idCliente` no se especifica en el payload, garantizando que todas las compras de usuarios registrados aparezcan correctamente en su perfil y historial de compras (además del panel de administración).
     - **Formateo Avanzado y Específico de Métodos de Pago en Historial de Compras:** Actualización de la función `formatearMetodoPago(metodo, idVenta)` en `app.js` para mostrar explícitamente la franquicia de tarjeta seleccionada (Visa, Mastercard, American Express, etc.) en Tarjetas de Crédito y Débito, y eliminar cualquier mención a "Mercado Pago" en Transferencias Bancarias (mostrándolas como "Transferencia Bancaria"). Además, se documentaron los campos opcionales recomendados para persistencia backend (`marcaTarjeta`, `bancoOrigen`) en `Venta` / DTOs en caso de requerir almacenamiento relacional directo en base de datos.
     - **Estabilidad de Vistas y Carrito:** Refinamiento en la gestión del carrito y modales para mantener la vista activa del usuario sin redirecciones innecesarias al catálogo principal.
     - **Corrección de Redirección y Estado de Landing Page tras Limpieza de Caché:** Sincronización del estado de visualización de la Landing Page con `localStorage` (`sintaxis_landing_vista`), asegurando que tras limpiar la caché o reingresar a la aplicación el botón **"Explorar Catálogo"** redirija de forma fluida y correcta al catálogo principal sin bloqueos.
- [x] **Corrección de Error Crítico de Sintaxis en Frontend (`app.js`):** Restauración de la declaración faltante `async function procesarCompraConMetodo(metodoPago, cardBrand)` para evitar el error de sintaxis `Uncaught SyntaxError: await is only valid in async functions` al procesar pagos y clics en "Explorar Catálogo".
- [x] **Corrección de Excepción NonUniqueResultException por Emails Duplicados en Clientes:** Actualización de `ClienteRepository`, `ClienteService`, `VentaService` y tests asociados para utilizar `findFirstByEmail` en lugar de `findByEmail`, previniendo errores 500/403 al consultar perfiles de usuario e historial con múltiples registros de cliente asociados al mismo email.
- [x] **Corrección de Filtrado de Ventas por Cliente en Mis Ventas / Mi Perfil:** Actualización en `VentaService.misVentas()` para incorporar un respaldo robusto mediante `clienteRepository.findFirstByEmail(email)` cuando `usuario.getCliente()` es nulo, garantizando que las compras de los clientes autenticados aparezcan correctamente en "Mi Perfil de Cliente".
- [x] **Corrección de Historial de Compras tras Borrado Lógico y Re-alta de Cliente (Emails Duplicados):**
    - **Causa raíz:** `findFirstByEmail` no filtraba por `activo` ni ordenaba; con dos filas para el mismo email (una inactiva vieja y una activa nueva), Postgres devolvía la inactiva y el perfil mostraba 0 compras aunque las ventas estaban correctamente asociadas al cliente activo.
    - **Repositorio:** `findFirstByEmail` ahora delega en `findFirstByEmailOrderByActivoDescIdClienteDesc`, priorizando siempre el cliente ACTIVO y, ante empates, el más reciente.
    - **Re-alta sin duplicados:** `ClienteService.guardar` reactiva el cliente inactivo existente (conservando ID, puntos e historial) en lugar de rechazar el email o crear otra fila. `actualizar` solo bloquea emails pertenecientes a clientes activos.
    - **Borrado seguro:** `ClienteService.eliminar` desvincula el `Usuario` antes del borrado lógico, evitando cuentas apuntando a clientes inactivos.
    - **Ventas:** `VentaService.guardar` fuerza el cliente propio del usuario con rol `CLIENTE` autenticado (ignora `idCliente` ajenos), valida que el cliente esté activo y rechaza ventas huérfanas de usuarios autenticados; `misVentas` cae al cliente activo por email si la relación apunta a uno inactivo.
    - **Tests nuevos:** reactivación de cliente inactivo, desvinculación de usuario, preferencia de cliente activo con email duplicado, venta de cliente autenticado y venta de invitado con `idCliente` inactivo.
- [x] **Ordenamiento de Ventas en Orden Cronológico Inverso (Más Recientes Primero):** Actualización en `VentaRepository` (`ORDER BY v.fecha DESC, v.idVenta DESC`) y en `cargarVentasAdmin()` (`app.js`) para asegurar que las ventas en la sección "Ventas" del panel de administración se muestren de forma impecable en orden cronológico inverso (nuevas ventas de hoy primero, seguidas de ayer, anteayer, etc.).
- [x] **Integración del Logo del Negocio y Mejoras de Landing Page / Frontend:**
   - Incorporación del logo oficial del negocio (`logo.jpg`) en la página inicial (landing page) como emblema circular con brillo neón y en la esquina superior izquierda del header principal.
   - Mejoras de diseño en la landing page: badge superior de colección 2026 y accesos directos rápidos a las categorías de Celulares y Accesorios.
   - Sistema de notificaciones toast flotantes integrado y verificado.
- [x] **Limpieza de Recursos Estáticos y Estandarización de Logo (`images/logosintaxis.png`):**
     - Eliminación de la carpeta obsoleta `assets/` y del logo antiguo/corrupto en formato foto (`src/main/resources/static/images/logo.jpg`).
     - Actualización de las referencias en `src/main/resources/static/index.html` (landing page y header) para apuntar directamente a `images/logosintaxis.png`, garantizando una visualización limpia, formato PNG optimizado y sin bloqueos ni errores 403.
- [x] **Eliminación de Caja en Logo y Forzado de Pantalla de Inicio (Landing Page):**
     - Eliminación de los contenedores con bordes rígidos y fondos (`div` box) alrededor del logo (`images/logosintaxis.png`) tanto en la landing page como en el header superior, reemplazándolos por un diseño limpio y sin caja con efecto de brillo neón (`drop-shadow`).
     - Ajuste en `app.js` y `index.html` para asegurar que la página de inicio (landing page) sea siempre la primera pantalla que aparece al cargar o refrescar la aplicación, independientemente de la pantalla o sesión anterior.
- [x] **Suite Verificada:** Pruebas pasadas exitosamente (`BUILD SUCCESS`).
- [x] **Ampliación y Alineación Perfecta del Logo en Home Page y Login Page (Modales):**
     - Aumento del tamaño del logo oficial (`images/logosintaxis.png`) en la página de inicio (landing page / hero) de 140px a 190px con brillo neón (`drop-shadow`).
     - Incorporación y rediseño del logo en el modal de inicio de sesión (Login Modal) con tamaño prominente (90px) y posicionamiento centralizado absoluto, eliminando cualquier desalineación previa.
     - Actualización coherente de los modales de Registro y Recuperación de Contraseña con el mismo estándar visual spotless, centrado perfecto y logo integrado.
- [x] **Aumento del Logo en 1 cm y Posicionamiento Óptimo en Landing Page:**
     - Incremento del diámetro/tamaño del logotipo central (`images/logosintaxis.png`) en el hero de la página de inicio en aproximadamente 1 cm (~38px, pasando de 190px a 228px).
     - Ajuste y optimización del posicionamiento, márgenes y espaciados en la landing page (`landingPageView` y `.hero-content`) para garantizar que se ajuste perfectamente al tamaño de la página, manteniendo la alineación centrada y una visualización impecable en todo tipo de pantallas.
- [x] **Creación y Reemplazo por Logo Vectorial 2D en SVG (`images/logo-terra.svg`):**
     - Creación desde cero de un archivo `.svg` vectorial limpio, plano y escalable (`src/main/resources/static/images/logo-terra.svg`) con diseño circular idéntico: anillo exterior de color azul marino oscuro con borde fino plateado/gris, texto superior arqueado en negrita blanca (`TERRA HSA`), texto inferior arqueado en azul claro (`CELULARES - ACCESORIOS`), círculo central con globo terráqueo en cian/turquesa claro y continentes simples en azul oscuro.
     - Fondo transparente fuera del círculo con colores planos y sin texturas fotográficas ni brillos artificiales.
     - Actualización de todas las referencias en la página de inicio (landing page y header) y páginas/modales de login, registro y recuperación de contraseña para apuntar a `images/logo-terra.svg`.
- [x] **Actualización de Logo Vectorial SVG y Login Page:**
     - **Continentes en Verde Vibrante y Costas Detalladas (`images/logo-terra.svg`):** Actualización del color de los continentes a verde vibrante (`#22c55e`) sobre el océano azul cian (`#06B6D4`), y refinamiento completo de sus rutas SVG para mostrar siluetas y costlines detalladas y reconocibles (América del Norte, Central y del Sur a la izquierda; Europa y África a la derecha).
     - **Aumento del Logo en el Login Page (`loginModal`):** Incremento del tamaño del logo en el modal de inicio de sesión de 90px a 120px para lograr una presencia más prominente y un balance visual perfecto con el formulario de acceso.
- [x] **Eliminación de `logo-terra.svg` y Retorno a `images/logosintaxis.png` con Restauración de Escala y Padding:**
     - Eliminación completa del archivo `src/main/resources/static/images/logo-terra.svg`.
     - Actualización de todas las referencias en `src/main/resources/static/index.html` (Landing Page, Header, Modales de Login, Registro y Recuperación de Contraseña) para utilizar nuevamente `images/logosintaxis.png`.
     - Verificación y restauración de la escala original y los tamaños originales de la página de inicio (Landing Page, 190px) y la página de login / modales (90px), manteniendo el logo perfectamente centrado.
- [x] **Limpieza y Procesamiento In-Place del Logo (`images/logosintaxis.png`):**
     - Inspección y procesamiento mediante script temporal de Python con Pillow (`PIL`).
     - Eliminación limpia del reflejo de luz (camera glare) en la parte superior central del anillo exterior (cerca de la 'A' en 'TERRA'), reemplazando los píxeles de brillo por el color azul oscuro circundante del anillo y preservando cuidadosamente las letras grises (`TERRA HSA`) y el borde plateado exterior.
     - Aplicación de suavizado de color y posterización sutil (filtro de mediana + estandarización de canales RGB) para lograr un aspecto plano, sólido y limpio de ilustración digital tipo 2D (sin apariencia granulada de foto), manteniendo intacto el fondo transparente.
     - Eliminación automática del script temporal de procesamiento para asegurar que únicamente `logosintaxis.png` sea actualizado.
- [x] **Corrección de Desplazamiento Vertical en la Página de Inicio (Landing Page):**
     - Actualización de `html` y `body` en `styles.css` con `min-height: 100vh` y `overflow-y: auto`.
     - Modificación de `#landingPageView` en `index.html` para reemplazar `justify-content: center` por `justify-content: flex-start` y asegurar que el contenido fluido con `min-height: 100vh` y `overflow-y: auto` permita scroll vertical completo sin cortar tarjetas inferiores ni botones CTA en pantallas de 100% zoom o menor altura.
- [x] **Ampliar Logo en Header de Navegación Superior:**
     - Incremento del tamaño del logo (`images/logosintaxis.png`) en el header de navegación superior de 48px a 86px de ancho y alto (aprox. 38px / 1 cm mayor), abarcando verticalmente desde el borde superior de la 'Terra HSA' hasta la parte inferior del subtítulo.
     - Mantenimiento de la relación de aspecto circular 1:1, centrado vertical junto al bloque de título y subtítulo mediante flexbox (`align-items: center`, `gap: 1.25rem`), garantizando un aspecto equilibrado, nítido y profesional.
- [x] **Ajuste y Contenedor del Logo en Header Superior:**
     - Incorporación de contenedor envolvente (logo wrapper) y actualización explícita del wrapper y de la imagen `logosintaxis.png` a `width: 72px; height: 72px; min-width: 72px; min-height: 72px; flex-shrink: 0;` en el header principal, eliminando restricciones previas y asegurando una proporción y ajuste perfectos junto al bloque de título y subtítulo de Terra HSA.
- [x] **Optimización de Estilos Forzados en Logo del Header Superior:**
     - Aplicación de estilos con `!important` (`width: 72px !important; height: 72px !important; min-width: 72px !important; min-height: 72px !important; max-width: none !important; max-height: none !important;`) directamente en la etiqueta `<img>` del logo en el header superior de `src/main/resources/static/index.html`.
     - Eliminación de cualquier restricción de tamaño en el contenedor padre (`div`), garantizando que el navegador renderice correctamente el tamaño deseado sin sobreescrituras de CSS.
- [x] **Aumento Adicional del Logo en el Header Superior a 110px:**
     - Incremento del tamaño del logo (`images/logosintaxis.png`) en el header de navegación superior de 72px a 110px (`width: 110px !important; height: 110px !important; min-width: 110px !important; min-height: 110px !important;`).
     - Ajuste del espaciado vertical y centrado en el header (`align-items: center`, `padding-top: 0.75rem`, `padding-bottom: 1.75rem`) in `styles.css` para asegurar una presentación equilibrada, cómoda y profesional del logo más grande.
- [x] **Pulido de Alineación, Contraste y Comportamiento Responsivo del Header (`index.html` y `styles.css`):**
     - **Agrupación de Botones de Navegación a la Derecha:** Reubicación del botón "Inicio" para que se sitúe limpiamente junto a "Iniciar Sesión" y "Carrito" en el lado derecho del header con altura y separación consistentes (`gap: 0.75rem`), eliminando su posición anterior en el bloque central de la marca.
     - **Mejora de Contraste del Badge del Carrito:** Asignación de un fondo oscuro de alto contraste (`background: #0f172a`) con texto blanco nítido (`color: #ffffff`) al contador `#cart-badge` dentro del botón "Carrito", asegurando perfecta legibilidad.
     - **Header Responsivo Avanzado:** Incorporación de `flex-wrap: wrap` y media queries específicas (`@media (max-width: 992px)` y `@media (max-width: 600px)`) para garantizar que al reducir o halver la ventana del navegador, el logo de 110px, título/subtítulo y botones de acción se ajusten y alineen ordenadamente sin solapamientos, compresiones ni desajustes visuales.
     - **Suite Verificada:** 391 tests pasando exitosamente (`BUILD SUCCESS`).
- [x] **Corrección de Posicionamiento del Footer en Landing Page:**
     - Eliminación de `position: absolute` y `bottom: 2.5rem` en el elemento de texto del footer ('TERRA HSA • EST. 2026 • KYŪ V1.0') dentro de `#landingPageView`.
     - Reubicación del footer en el flujo normal del documento (`display: flex; flex-direction: column`) con margen superior e inferior adecuado (`margin-top: 4rem; margin-bottom: 1.5rem;`) para garantizar que se posicione de forma natural al final de la página (por debajo de todas las tarjetas de características y botones CTA) sin solaparse nunca con el contenido al hacer scroll vertical.
     - **Suite Verificada:** 391 tests pasando exitosamente (`BUILD SUCCESS`).
- [x] **Eliminación de Campos de Comprobante / CBU de Origen en la Sección de Tarjeta de Débito:**
     - Actualización en `src/main/resources/static/modal_pago.js` para omitir los campos de CBU/CVU de origen y Alias Bancario (`payDebitoCbu`, `payDebitoAlias`) cuando el método de pago seleccionado es Tarjeta de Débito (`MERCADO_PAGO_DEBITO`), manteniendo dichos campos únicamente en Tarjeta de Crédito y asegurando un flujo de pago con tarjeta de débito limpio y sin fricciones innecesarias.
     - **Suite Verificada:** 391 tests pasando exitosamente (`BUILD SUCCESS`).
- [x] **Pulido Quirúrgico de la Sección de Tarjeta de Crédito (`modal_pago.js`):**
     - **Actualización de Descripción de Crédito:** Reemplazo de la descripción genérica de tarjeta para la sección de crédito, eliminando cualquier mención a CBU/CVU de origen ('Ingresa los datos de tu tarjeta de crédito para el pago en cuotas.').
     - **Verificación de Botón Volver y Aislamiento:** Confirmación de la presencia exacta del botón "← Volver" con comportamiento idéntico al resto de métodos (`onclick="cerrarModalDetallePago(); mostrarModalPago();"`), manteniendo los campos CBU/CVU excluidos de la tarjeta de crédito y sin tocar lógica de backend ni otros métodos de pago.
     - **Suite Verificada:** 391 tests pasando exitosamente (`BUILD SUCCESS`).
- [x] **Flujo Unificado y Sin Fricción para Transferencia Bancaria y Pago con QR (`modal_pago.js`):**
     - Actualización en `src/main/resources/static/modal_pago.js` para eliminar los campos obligatorios de CBU/CVU de origen y número de comprobante/referencia en la sección de Transferencia Bancaria (`MERCADO_PAGO_TRANSFERENCIA`), volviéndolos opcionales exactamente igual que en el flujo de Tarjeta de Débito y Crédito. Esto elimina los bloqueos de validación HTML5 que impedían que apareciera el formulario de registro post-compra o provocaban reintentos y duplicidad de ventas en el panel de administración.
     - **Suite Verificada:** 391 tests pasando exitosamente (`BUILD SUCCESS`).
- [x] **Endurecimiento de Autorización en Endpoints de Reposición de Stock (`PATCH .../stock`):**
     - Se añadieron matchers `PATCH` para `/api/celulares/**` y `/api/accesorios/**` en `SecurityConfig` exigiendo `ROLE_ADMIN` o `ROLE_EMPLEADO`, cubriendo el bypass previo por el que un `ROLE_CLIENTE` autenticado podía inflar el inventario.
     - Defensa en profundidad: se agregó `@PreAuthorize("hasAnyRole('ADMIN','EMPLEADO')")` en `CelularController.reponerStock` y `AccesorioController.reponerStock`.
     - Tests de integración reales en `SecurityDataIntegrityIntegrationTest` con H2: CLIENTE recibe 403 (celulares y accesorios), ADMIN y EMPLEADO reponen stock correctamente, verificando que el stock no se modifica en los intentos denegados.
     - **Suite Verificada:** 517 tests pasando exitosamente (`mvn test`, perfil `test`, H2), 0 fallos y 0 errores.
- [x] **Dockerización de Producción y Endurecimiento de Configuración:**
     - `Dockerfile`: etapa final sobre `eclipse-temurin:17-jre-alpine`, usuario no-root `app` (UID/GID 1000), `/app/uploads` propio y escribible, `HEALTHCHECK` liviano con `wget` sobre `/`, y copia del JAR con `--chown`.
     - `docker-compose.yml`: `SPRING_PROFILES_ACTIVE=prod` y `MP_SIMULATION_ENABLED=false` forzados, secretos vía `env_file: .env`, sin puerto público de PostgreSQL (solo red interna), bind mount `./uploads:/app/uploads` para UID 1000, y `SPRING_JPA_HIBERNATE_DDL_AUTO` configurable para el primer arranque.
     - `application-prod.yml`: `ddl-auto=validate`, `show-sql=false`, Swagger/OpenAPI deshabilitado y `server.forward-headers-strategy=framework`.
     - CORS configurable por `CORS_ALLOWED_ORIGINS` (`SecurityConfig` + `application.yml`), con default seguro y sin regresión para orígenes locales.
     - `DB_SSLMODE` configurable para permitir TLS en DB externa o tráfico interno Docker sin TLS.
     - Nuevo `.env.example` con todos los placeholders (JWT, MP, ADMIN, DB, CORS) y `.gitignore` ajustado para versionarlo sin exponer `.env`.
     - Verificación: `docker compose config` OK, `docker build` OK (imagen `sintaxis-api:prod`), usuario `uid=1000(app)`, `/app/uploads` escribible, healthcheck configurado, y **517 tests pasando** (0 fallos, 0 errores).
- [x] **Aislamiento de Carrito por Usuario y Validación de Expiración de Sesión al Cargar (`app.js`):**
  - **Causa raíz carrito:** todas las sesiones compartían la clave global `sintaxis_carrito`; ahora cada cliente usa `carrito_<idCliente>` (fallback email/token) y se migran/limpian una sola vez las claves legadas `sintaxis_carrito` y `carrito` solo para el usuario autenticado, sin mezclar invitados.
  - **Ciclo de vida:** login/registro cargan exclusivamente el carrito del usuario; logout/inactividad/401/expiración vacían memoria y eliminan la clave activa; venta exitosa limpia el carrito; fallo/timeout de creación de pago online preserva el carrito para reintentar; productos repetidos incrementan cantidad.
  - **Causa raíz sesión stale:** no existía timestamp de expiración persistido, por lo que `restaurarEstadoAuthAlCargar()` rehidrataba el último cliente tras apagar/recargar. Se persiste `sintaxis_sesion_expira` (now + 5 min) al renovar actividad y al iniciar sesión; al cargar se valida token+rol+expiración futura y, si falta o venció, se limpia auth y carrito antes de renderizar. Ctrl+F5 con sesión vigente conserva el carrito del mismo usuario.
  - **Tests:** nuevo `src/test/js/cart-session-isolation.test.js` (aislamiento A/B, limpieza tras venta, conservación ante fallo/timeout de pago, duplicados, sesión vencida/sin timestamp, recarga vigente, migración legacy, logout); tests existentes actualizados a claves por usuario y expiración válida. `node --test src/test/js/*.test.js` → 62 tests OK (0 fallos); `./mvnw test -Dspring.profiles.active=test` → 565 tests, 0 fallos/errores, BUILD SUCCESS (H2).
- [x] **Endurecimiento de Sesión y Almacenamiento (sessionStorage + carrito sin datos de pago) (`app.js`, `simulated-checkout.js`, `AGENTS.md`, `docs/constitution.md`):**
  - **Causa raíz:** el JWT/rol/identidad y la expiración vivían en `localStorage`, sobreviviendo al cierre de pestaña/navegador; además `formatearMetodoPago()` leía franquicias legadas (`sintaxis_brand_*`) de `localStorage` y el carrito podía conservar campos arbitrarios de un objeto de producto.
  - **Sesión:** todas las claves de auth (`sintaxis_token`, `sintaxis_rol`, `sintaxis_email`, `sintaxis_idCliente`, VIP/puntos y `sintaxis_sesion_expira`) se leen/escriben exclusivamente en `sessionStorage`; al arrancar se purgan las claves legadas de `localStorage` (incluido el alias `sintaxis_session_expira`) y `simulated-checkout.js` lee el token de `sessionStorage`. **Efecto de upgrade intencional:** usuarios con sesión previa en `localStorage` deberán iniciar sesión una vez (se documenta como comportamiento de release).
  - **Carrito y pagos:** clave por identidad no sensible (`carrito_<idCliente>` o email, nunca el JWT); lista blanca estricta de producto (`idProducto`, `nombre`, `precio`, `cantidad`, `stock`, `imagenUrl`) aplicada al agregar, cargar, migrar y guardar; se purgan restos de pago (`sintaxis_brand_*`, `sintaxis_card*`, `sintaxis_cvv*`, etc.). `formatearMetodoPago()` ya no lee almacenamiento; `modal_pago.js` y `simulated-checkout.js` no escriben datos de pago.
  - **Migración segura y flujos preservados:** el carrito legado global no se muestra ni asocia antes de login; solo se migra tras login/autenticación real con `idCliente` coincidente y, si no coincide o es desconocido, se descarta. Ctrl+F5 en la misma pestaña conserva sesión y carrito; inactividad (5 min), logout, expiración/401 limpian auth y carrito; venta exitosa limpia carrito y fallo/timeout de pago online lo conserva; CTA públicos de landing no cierran sesión y “Mi Perfil” sigue exigiendo auth.
  - **Tests:** nuevo `src/test/js/storage-hardening.test.js` y suites JS actualizadas a `sessionStorage`/almacenes separados (incluye migración legada post-login match/mismatch/unknown, lista blanca anti-datos de pago, CTA públicos, “Mi Perfil”, auditoría estática de pagos). `node --test src/test/js/*.test.js` → 70 tests OK (0 fallos); `./mvnw test -Dspring.profiles.active=test` → 565 tests, 0 fallos/errores, BUILD SUCCESS (H2).
- [x] **Ajuste Responsivo del Panel Admin, Tabs y Tablas (`index.html`, `styles.css`):**
  - Panel admin ampliado a `width: min(1200px, 96vw)` centrado con padding fluido; toolbar con `flex-wrap` y búsqueda adaptable.
  - Pestaña "Ventas" siempre visible: `#adminTabs` usa `flex-wrap: wrap`, `gap: 8px` y `overflow: visible` en desktop y móvil (sin recorte ni ensanchamiento vertical de botones).
  - Tablas admin con `table-layout: auto`, scroll horizontal propio (`overflow: auto`) y `min-width` por sección para mantener columnas legibles; acciones (Stock/Editar/Eliminar) con `flex-wrap` y sin desbordar la fila; nombres de producto con salto de línea seguro.
  - Verificación aislada en navegador a 1280px, 768px y 375px: todos los tabs dentro del viewport, tablas con scroll horizontal y botones de acción dentro de la tabla; sin errores JS nuevos. `node --check` OK, `node --test src/test/js/*.test.js` → 73 tests OK; `./mvnw test -Dspring.profiles.active=test` → 578 tests, 0 fallos/errores (H2).
- [x] **Auditoría de Decremento de Stock en Compras (`VentaService`, `ProductoRepository`):** Se verificó que el stock SÍ se descuenta correctamente en la misma transacción de creación de la venta.
  - **Flujo:** `VentaService.guardar()` (clase `@Transactional`) consolida líneas, y por cada producto ejecuta `ProductoRepository.reducirStockAtomico(id, cantidad)` (UPDATE JPQL atómico `stock = stock - cantidad WHERE stock >= cantidad AND activo`), que valida `stock >= cantidad` en la propia sentencia y lanza `StockInsuficienteException` (400) si no alcanza. Luego persiste `Venta` + `DetalleVenta` en la misma transacción.
  - **Modelo de reserva:** la venta se crea `Pendiente` (stock reservado de inmediato); `Pagada`/`Entregada` conservan el descuento; `Cancelada`/`Rechazada`/`Reembolsada`/`Contracargo` restauran stock (`devolverStock`). EFECTIVO/TRANSFERENCIA quedan `Pendiente` hasta confirmación manual; Mercado Pago confirma por webhook/simulación.
  - **Verificación manual en dev (PostgreSQL):** compra 1 celular + 1 accesorio redujo stock 25→24 y 39→38; al cancelar la venta de prueba se restauró a 25 y 39 (sin datos residuales).
  - **Test de regresión:** nuevo `compraConCelularYAccesorioDecrementaStockDeAmbosProductosEnLaMismaTransaccion` en `BackofficeStorefrontEndToEndIntegrationTest` (compra mixta 2 productos, verifica decremento en creación y no-duplicación tras confirmar). `./mvnw test -Dspring.profiles.active=test` → 579 tests, 0 fallos/errores (H2).
- [x] **Pre-Docker Hardening de Mercado Pago (Webhooks, Firma, Idempotencia, URLs y Simulación):**
  - **Webhooks idempotentes por estado:** `MercadoPagoWebhookEvent` y su repositorio ahora usan la clave lógica `(data_id, tipo, mp_status)` con restricción única `uk_mp_webhook_data_id_tipo_status`; `MercadoPagoWebhookService` consulta siempre el pago server-side, normaliza estado y permite transiciones `pending -> approved` del mismo pago sin duplicar efectos ante reintentos idénticos.
  - **Firma con tolerancia:** `SdkMercadoPagoSignatureValidator` valida HMAC-SHA256 con comparación en tiempo constante del SDK y rechaza timestamps fuera de tolerancia configurable (`mercadopago.webhook.timestamp-tolerance`, env `MP_WEBHOOK_TIMESTAMP_TOLERANCE`, default `PT5M`), manteniendo respuesta genérica 401.
  - **Idempotencia determinista en Checkout Pro:** `SdkMercadoPagoGateway` envía `X-Idempotency-Key: sintaxis-venta-<idVenta>` vía `MPRequestOptions` en `PreferenceClient.create(request, options)`.
  - **URLs y simulación:** nuevas propiedades `MP_BACK_URL` / `MP_PUBLIC_URL` con fallback en dev a `FRONTEND_BASE_URL`; `ProductionSafetyValidator` exige en `prod` URLs HTTPS públicas (sin localhost) para notificación, back y public; simulación restringida a `dev` (`@Profile("dev & !docker & !prod")` y bloqueo también en `docker`).
  - **Tests:** suites unitarias/integración actualizadas y nuevas (transición pending->approved, firma expirada, idempotency key determinista, perfil/gate de simulación, validación prod de URLs HTTPS). `node --test src/test/js/*.test.js` → 96 tests OK; `./mvnw test -Dspring.profiles.active=test` → 653 tests, 0 fallos/errores, BUILD SUCCESS (H2).
