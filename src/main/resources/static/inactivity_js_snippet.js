// ============================================================================
// REFERENCIA HISTÓRICA - NO SE CARGA EN index.html
// ============================================================================
// La implementación real y única del cierre de sesión por inactividad vive en
// `app.js` (bloque "GESTIÓN DE INACTIVIDAD").
//
// Este archivo se conservaba como copia suelta del snippet original y quedó
// desactualizado (no revocaba el token en el backend, no removía listeners y
// no detectaba la suspensión del navegador). Para evitar divergencias y
// regresiones, no debe copiarse de aquí: cualquier cambio debe hacerse en
// `app.js`, que es la única fuente de verdad.
//
// Verificación: node --test src/test/js/session-timeout.test.js
// ============================================================================
