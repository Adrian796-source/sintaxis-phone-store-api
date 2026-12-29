# 🔐 Configuración de variables de entorno en IntelliJ IDEA

Guía para ejecutar **Sintaxis Phone Store API** en local desde IntelliJ IDEA **sin depender de variables exportadas en `~/.bashrc`**. La aplicación lee las variables desde el entorno del proceso Java; este documento explica cómo inyectarlas desde los archivos `.env` del proyecto.

> ⚠️ **Seguridad:** `.env` y `.env.test` contienen secretos reales y están ignorados por Git. Nunca los commitees ni los compartas. Usá `.env.example` como plantilla versionable.

---

## 1. Archivos de entorno del proyecto

| Archivo | Uso | ¿Versionado? |
|---|---|---|
| `.env` | Ejecución local de la app (perfil `dev`, PostgreSQL local) | ❌ No (gitignored) |
| `.env.test` | Ejecución de tests (`test` + H2) | ❌ No (gitignored) |
| `.env.example` | Plantilla con todas las claves, sin secretos reales | ✅ Sí |

Spring Boot **no lee archivos `.env` por sí solo**: hay que cargarlos en la Run Configuration de IntelliJ (Método A o B). Docker Compose los lee mediante `env_file: .env`, pero este documento es solo para ejecución local en el IDE.

---

## 2. Variables requeridas por la aplicación

### 2.1 Bloqueantes (la app no arranca si faltan)

| Variable | Dónde se usa | ¿Tiene default? | Estado en `.env` | Estado en `.env.test` |
|---|---|---|---|---|
| `DB_USER` | `spring.datasource.username` | ❌ No | ✅ | ✅ |
| `DB_PASSWORD` | `spring.datasource.password` | ❌ No | ✅ | ✅ |
| `JWT_SECRET` | `jwt.secret` (mín. 32 bytes) | ❌ No | ✅ | ✅ |
| `ADMIN_EMAIL` | `admin.email` → `DataInitializer` | ❌ No | ✅ | ⚠️ Ausente (no se necesita en tests) |
| `ADMIN_PASSWORD` | `admin.password` → `DataInitializer` | ❌ No | ✅ | ⚠️ Ausente (no se necesita en tests) |

`DataInitializer` tiene `@Profile("!test")`, por eso los tests no requieren `ADMIN_*`. Si ejecutás la **app** con `.env.test`, fallará al resolver `admin.email`.
`JWT_SECRET` debe tener al menos 32 bytes; generá uno con `openssl rand -base64 48`.

### 2.2 Opcionales o con default

| Variable | Default | Notas |
|---|---|---|
| `DB_HOST` | `localhost` | ✅ presente en ambos archivos |
| `DB_PORT` | `5432` | ✅ presente en ambos archivos |
| `DB_SSLMODE` | `require` | ⚠️ **Para PostgreSQL local agregá `DB_SSLMODE=disable`**; si no, el driver intenta TLS y la conexión puede fallar |
| `JWT_BLACKLIST_ENABLED` | `true` | ✅ en `.env` |
| `JWT_BLACKLIST_CLEANUP` | `3600000` | ✅ en `.env` |
| `MP_ACCESS_TOKEN` | vacío | ⚠️ comentado en `.env` → gateway online deshabilitado |
| `MP_PUBLIC_KEY` | vacío | ⚠️ comentado en `.env` |
| `MP_WEBHOOK_SECRET` | vacío | ⚠️ comentado en `.env` |
| `MP_SIMULATION_ENABLED` | `false` | ✅ `true` en `.env` (checkout simulado local) |
| `MP_NOTIFICATION_URL` | `http://localhost:8080/api/webhooks/mercadopago` | ✅ en `.env` (prod exige HTTPS pública) |
| `MP_BACK_URL` | `FRONTEND_BASE_URL` o `http://localhost:8080` | URL base de retorno (prod exige HTTPS pública) |
| `MP_PUBLIC_URL` | `FRONTEND_BASE_URL` o `http://localhost:8080` | URL pública de la tienda/simulación (prod exige HTTPS pública) |
| `MP_WEBHOOK_TIMESTAMP_TOLERANCE` | `PT5M` | Tolerancia de timestamp para `x-signature` |
| `FRONTEND_BASE_URL` | `http://localhost:8080` | ✅ en `.env` (fallback de back/public URL) |
| `MP_STATEMENT_DESCRIPTOR` | `SINTAXIS` | ✅ en `.env` |
| `MP_CURRENCY` | `ARS` | ✅ en `.env` |
| `CORS_ALLOWED_ORIGINS` | lista con `localhost:8080/3000/5173/4200` | opcional en local |
| `VENTAS_PENDIENTES_*` | `1440` / `300000` / `60000` | opcional |
| `SPRING_PROFILES_ACTIVE` | `dev` (`spring.profiles.default`) | ✅ `dev` en `.env` |

### 2.3 Variables que **no** tienen efecto

- `JWT_TEST_SECRET` solo lo usa `TokenBlacklistServiceTest`, que además tiene fallback propio.

### 2.4 Comportamiento con Mercado Pago vacío

Con `MP_ACCESS_TOKEN` / `MP_WEBHOOK_SECRET` vacíos **la app no se cae** (en `dev`/`docker`): el checkout online queda deshabilitado (`/api/pagos/estado` → `configurado:false`) y los webhooks se rechazan por firma inválida. Para desarrollo local usá `MP_SIMULATION_ENABLED=true` (valor actual de `.env`) y el archivo `simulated-checkout.html`. **Nunca** habilites la simulación con perfil `prod`. En producción (perfil `prod`) estos secretos son obligatorios: `ProductionSafetyValidator` aborta el arranque si faltan `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET`, `MP_NOTIFICATION_URL`, `MP_BACK_URL` o `MP_PUBLIC_URL` (estas tres deben ser HTTPS públicas y no localhost), o si `MP_SIMULATION_ENABLED=true`.

---

## 3. Método A (recomendado): plugin **EnvFile**

Carga el `.env` automáticamente en cada Run/Debug sin copiar valores a mano.

### 3.1 Instalación

1. Abrí IntelliJ IDEA → **File → Settings** (Linux: `Ctrl+Alt+S`; macOS: `⌘,`).
2. **Plugins → Marketplace**.
3. Buscá **`EnvFile`** (plugin de soporte de archivos `.env`).
4. **Install** y reiniciá el IDE si lo pide.

### 3.2 Configurar la ejecución de la aplicación

1. **Run → Edit Configurations…**
2. Seleccioná (o creá con **`+` → Spring Boot**) la configuración de la app:
   - **Name:** `Sintaxis - local`
   - **Main class:** `com.adrian.sintaxis.SintaxisApplication`
   - **Use classpath of module:** el módulo del proyecto
3. En la sección **Environment variables**, marcá **`Enable EnvFile`** (en algunas versiones aparece como pestaña **EnvFile**).
4. Hacé clic en **`+` → seleccioná `<raíz-del-proyecto>/.env`**.
5. Opcional: activá **`Substitute environment variables in .env file`** si usás referencias `${VAR}` dentro del `.env`.
6. **Apply → OK** y ejecutá con **Run** (`Shift+F10`) o **Debug** (`Shift+F9`).

> 💡 Para que aplique a futuras configuraciones: **Edit Configurations → Edit configuration templates… → Spring Boot** y repetí los pasos 3–6 antes de crear nuevas configuraciones.

### 3.3 Verificación

En el log de arranque deberías ver, entre otras cosas:

```text
The following 1 profile is active: "dev"
HikariPool-1 - Starting...
HikariPool-1 - Start completed.
```

Si ves errores de conexión a PostgreSQL, revisá `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD` y agregá `DB_SSLMODE=disable` al `.env`. Si ves `Could not resolve placeholder 'JWT_SECRET'`, el `.env` no se cargó: repetí los pasos 3–4.

### 3.4 Tests con EnvFile (opcional)

Los tests **no necesitan** `.env.test` (ver sección 5). Si querés cargarlo igual:

1. **Run → Edit Configurations… → Edit configuration templates… → JUnit**.
2. Marcá **`Enable EnvFile`** y agregá `<raíz-del-proyecto>/.env.test`.

---

## 4. Método B (alternativa): variables manuales en la Run Configuration

Útil si no querés instalar plugins. Implica duplicar valores y actualizarlos a mano cuando cambie el `.env`.

1. **Run → Edit Configurations… → `+` → Spring Boot**.
2. **Main class:** `com.adrian.sintaxis.SintaxisApplication`.
3. En **Environment variables**, hacé clic en el ícono de edición (o `Shift+Enter`).
4. Cargá los pares `NOMBRE=valor`:
   - **Opción tabla (recomendada):** `+` por cada variable (evita problemas con espacios o `;` en contraseñas).
   - **Opción texto:** pegá los pares separados por `;`:

```text
DB_HOST=localhost;DB_PORT=5432;DB_USER=postgres;DB_PASSWORD=TU_PASSWORD;DB_SSLMODE=disable;JWT_SECRET=TU_SECRETO_DE_32_BYTES;ADMIN_EMAIL=admin@example.com;ADMIN_PASSWORD=TU_PASSWORD_ADMIN;MP_SIMULATION_ENABLED=true;MP_NOTIFICATION_URL=http://localhost:8080/api/webhooks/mercadopago;FRONTEND_BASE_URL=http://localhost:8080
```

5. **Apply → OK**.

> Para tests: **Edit configuration templates → JUnit** y cargá `JWT_SECRET` (o nada, porque `application-test.yml` ya tiene fallback). No es necesario cargar `DB_*`: los tests usan H2.

> 🔒 No dejes contraseñas en capturas, issues ni commits. Si el valor contiene `;` o espacios, usá la tabla con `+`.

---

## 5. Verificación de la configuración de tests

`src/test/resources/application-test.yml` está preparado para ejecutarse **sin cargar `.env.test`**:

| Mecanismo | Detalle |
|---|---|
| Perfil | Todos los tests con contexto Spring usan `@ActiveProfiles("test")` (`{"test","dev"}` en el flujo simulado) |
| Base de datos | `jdbc:h2:mem:testdb` + `H2Dialect` + `create-drop`; nunca toca PostgreSQL |
| JWT | `jwt.secret=${JWT_SECRET:clave-falsa-para-tests-123456789}` → fallback si la variable no existe |
| Admin | `DataInitializer` es `@Profile("!test")`, por lo que `admin.email`/`admin.password` no se resuelven en tests |
| `JWT_TEST_SECRET` | `TokenBlacklistServiceTest` usa `System.getenv().getOrDefault("JWT_TEST_SECRET", "clave-falsa-...")` |
| Mercado Pago | Valores ficticios (`TEST-...`); los tests mockean el gateway |

Por lo tanto, `mvn test` (o la ejecución de tests desde IntelliJ sin EnvFile) funciona **sin** `.env.test`. Las credenciales reales de PostgreSQL y Mercado Pago **no** se usan en tests.

Para confirmarlo:

```bash
./mvnw test
```

---

## 6. Solución de problemas

| Síntoma | Causa probable | Solución |
|---|---|---|
| `Could not resolve placeholder 'JWT_SECRET'` | El `.env` no se cargó | Verificá **Enable EnvFile** y la ruta absoluta del archivo |
| `Could not resolve placeholder 'DB_USER'`/`DB_PASSWORD` | Faltan variables obligatorias | Completalas en `.env` y recargá la Run Configuration |
| `The server does not support SSL` / error de conexión | `DB_SSLMODE` en `require` | Agregá `DB_SSLMODE=disable` al `.env` para PostgreSQL local |
| `Port 8080 was already in use` | Otro proceso/instancia en 8080 | Detené el proceso o cambiá `server.port`; el contenedor Docker usa 8081 |
| No aparece la opción **Enable EnvFile** | Plugin viejo o no instalado | Actualizá/reinstalá EnvFile o usá el Método B |
| Los tests fallan solo en IDE, no en Maven | Run Configuration de JUnit con variables viejas | Usá la plantilla JUnit limpia o `./mvnw test` |

### Reglas de formato del `.env`

- Una variable por línea: `CLAVE=valor`.
- Sin `export`, sin comillas y sin espacios alrededor de `=`.
- Comentarios con `#` al inicio de línea.
- Evitá CRLF; el proyecto usa LF.
- No repitas claves (la última suele ganar, pero genera confusión).

---

## 7. Checklist rápido

- [ ] `.env` existe en la raíz y tiene `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`.
- [ ] Para PostgreSQL local: `DB_SSLMODE=disable`.
- [ ] Run Configuration apunta a `com.adrian.sintaxis.SintaxisApplication`.
- [ ] EnvFile habilitado con `<raíz-del-proyecto>/.env` (o variables cargadas a mano).
- [ ] Arranca mostrando perfil `dev` y `HikariPool-1 - Start completed`.
- [ ] `./mvnw test` pasa sin necesidad de cargar `.env.test`.
