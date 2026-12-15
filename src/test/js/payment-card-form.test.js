const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const STATIC = path.join(__dirname, '..', '..', 'main', 'resources', 'static');
const MODAL = fs.readFileSync(path.join(STATIC, 'modal_pago.js'), 'utf8');
const SIMULATED = fs.readFileSync(path.join(STATIC, 'simulated-checkout.html'), 'utf8');
const SIMULATED_JS = fs.readFileSync(path.join(STATIC, 'simulated-checkout.js'), 'utf8');

test('crédito y débito NO recolectan datos de tarjeta en la tienda', () => {
    const inicio = MODAL.indexOf('function mostrarModalDetallePago');
    const fin = MODAL.indexOf('function cerrarModalDetallePago');
    const bloque = MODAL.slice(inicio, fin);

    assert.match(bloque, /metodo\.includes\('CREDITO'\) \|\| metodo\.includes\('DEBITO'\)/);
    // La tienda nunca pide PAN, vencimiento, CVV ni titular.
    assert.doesNotMatch(bloque, /id="payCardNumber"/);
    assert.doesNotMatch(bloque, /id="payCardExpiry"/);
    assert.doesNotMatch(bloque, /id="payCardCvv"/);
    assert.doesNotMatch(bloque, /id="payCardHolder"/);
    assert.match(bloque, /No ingreses datos de tarjeta en esta tienda/);
    assert.match(bloque, /checkout seguro de Mercado Pago/);
    assert.match(bloque, /payCardInstallments/);
});

test('ya no existen formateadores de tarjeta ni CBU hardcodeado', () => {
    assert.doesNotMatch(MODAL, /formatearNumeroTarjeta/);
    assert.doesNotMatch(MODAL, /formatearVencimientoTarjeta/);
    assert.doesNotMatch(MODAL, /formatearCbu/);
    assert.doesNotMatch(MODAL, /0000003100012345678901/);
    assert.doesNotMatch(MODAL, /sintaxis\.store\.banco/);
});

test('la confirmación sigue delegando en procesarCompraConMetodo sin tocar la simulación', () => {
    const inicio = MODAL.indexOf('function confirmarPagoConDatos');
    const bloque = MODAL.slice(inicio);
    assert.match(bloque, /procesarCompraConMetodo\(metodo\)/);
    assert.match(SIMULATED_JS, /simular\('aprobar'\)/);
    assert.match(SIMULATED_JS, /simular\('rechazar'\)/);
});

test('el checkout simulado muestra el error real del backend', () => {
    assert.match(SIMULATED, /<script src="simulated-checkout\.js[^"]*" defer><\/script>/);
    assert.match(SIMULATED_JS, /leerMensajeError/);
    assert.match(SIMULATED_JS, /data\.error \|\| data\.message/);
    assert.match(SIMULATED_JS, /JSON\.parse\(texto\)/);
    assert.match(SIMULATED_JS, /perfil/);
    assert.match(SIMULATED_JS, /MP_SIMULATION_ENABLED=true/);
    assert.match(SIMULATED_JS, /HTTP 404/);
    assert.match(SIMULATED_JS, /Sesión inválida o expirada/);
});
