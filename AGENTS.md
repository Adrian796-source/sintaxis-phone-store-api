# Contexto del Proyecto: Sintaxis Phone Store API

## Stack Tecnológico (Backend)
- **Lenguaje:** Java 17
- **Framework:** Spring Boot 3.x
- **Seguridad:** Spring Security + JWT + Rotación / Blacklist de Tokens
- **Persistencia:** JPA / Hibernate
- **Base de Datos:** PostgreSQL (producción) / H2 (test)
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

## Reglas para el Frontend (Lo que vas a construir)
- **Stack Frontend:** HTML5, CSS3 y JavaScript Vanilla (puro). 
- **PROHIBIDO:** No usar React, Angular, Vue, Bootstrap, Tailwind ni ninguna librería externa. Todo debe ser CSS puro.
- **Diseño:** Tema oscuro (Dark Mode), moderno, minimalista y responsive. Inspirado en la app "Kyū".
- **Consumo de API:** Usar `fetch()` nativo para comunicarse con el backend en `http://localhost:8080`.
- **Persistencia Local:** El carrito de compras debe guardarse en `localStorage`.
- **Seguridad Frontend:** Ocultamiento estricto de paneles y componentes de administración mediante validación estricta de roles (`ADMIN`, `EMPLEADO`) leídos desde `localStorage`.

## Reglas de Máxima Seguridad para E-commerce (Mercado Pago y Transacciones)
- **Validación Estricta de Payloads de Pago:** Todos los métodos de pago (incluyendo `MERCADO_PAGO_CREDITO`, `MERCADO_PAGE_DEBITO`, `MERCADO_PAGO_TRANSFERENCIA`, `MERCADO_PAGO_QR`, `EFECTIVO`) deben validarse estrictamente tanto en el cliente como en el backend (`VentaRequestDTO` / `VentaService`).
- **Integridad de Precios y Stock:** El backend nunca debe confiar en los precios enviados por el cliente; debe recalcular los subtotales y totales consultando directamente la base de datos y validar de forma atómica el stock disponible antes de confirmar la transacción.
- **Aislamiento de Credenciales y Secretos:** Está prohibido hardcodear credenciales, tokens o Client IDs de pasarelas de pago; deben residir exclusivamente en variables de entorno o `application.properties`.
- **Claridad y Transparencia en Franquicias de Pago (UX de Checkout):** Al seleccionar métodos de pago con tarjeta (crédito o débito), la interfaz de usuario debe reflejar explícitamente la marca y franquicia elegida por el usuario (Visa, Mastercard, etc.) en la retroalimentación y confirmaciones de compra, evitando confusiones genéricas con las pasarelas intermedias, y agilizando flujos como el pago en efectivo sin fricciones innecesarias (ej. cálculo de vuelto).
- **Vinculación Obligatoria e Inquebrantable de Compras y Clientes Autenticados:** Toda compra realizada por un usuario con sesión iniciada debe asociarse de forma infalible a su perfil de cliente en la base de datos (tanto mediante ID explícito como por resolución automática desde el contexto de seguridad JWT en el backend si el ID no se envía). Queda estrictamente prohibido que las compras de usuarios autenticados queden huérfanas como "clientes invitados", garantizando que su historial y acumulación de puntos VIP aparezcan siempre de forma transparente en su perfil.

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
