const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

const INICIO = 'async function procesarCompraConMetodo(metodoPago)';
const FIN = 'async function iniciarCheckoutMercadoPago(idVenta, token)';

function extraerProcesarCompra() {
    const desde = FUENTE.indexOf(INICIO);
    const hasta = FUENTE.indexOf(FIN);
    assert.ok(desde >= 0, 'No se encontró procesarCompraConMetodo en app.js');
    assert.ok(hasta > desde, 'No se encontró iniciarCheckoutMercadoPago en app.js');
    return FUENTE.slice(desde, hasta);
}

function crearEntorno({ rol = 'ROLE_CLIENTE', token = 'jwt-cliente', carrito = [] } = {}) {
    const estado = {
        storage: new Map(),
        fetch: [],
        carritoVaciado: 0,
        alertas: [],
        confirmaciones: [],
        checkoutOnline: [],
        refrescosCatalogo: 0
    };
    if (token !== null) estado.storage.set('sintaxis_token', token);
    if (rol !== null) estado.storage.set('sintaxis_rol', rol);

    const localStorage = {
        getItem: clave => estado.storage.has(clave) ? estado.storage.get(clave) : null,
        setItem: (clave, valor) => estado.storage.set(clave, String(valor)),
        removeItem: clave => estado.storage.delete(clave)
    };
    const sessionStorage = {
        getItem: clave => estado.storage.has(clave) ? estado.storage.get(clave) : null,
        setItem: (clave, valor) => estado.storage.set(clave, String(valor)),
        removeItem: clave => estado.storage.delete(clave)
    };

    const contexto = {
        window: {},
        localStorage,
        sessionStorage,
        carrito,
        METODOS_MERCADO_PAGO_ONLINE: [
            'MERCADO_PAGO_CREDITO',
            'MERCADO_PAGO_DEBITO',
            'MERCADO_PAGO_QR'
        ],
        normalizarIdProducto: id => id,
        esClienteAutenticado: () => Boolean(sessionStorage.getItem('sintaxis_token'))
            && sessionStorage.getItem('sintaxis_rol') === 'ROLE_CLIENTE',
        exigirClienteParaComprar: () => false,
        vaciarCarrito: () => { estado.carritoVaciado++; },
        cargarProductos: async () => { estado.refrescosCatalogo++; },
        mostrarConfirmacionCompra: datos => estado.confirmaciones.push(datos),
        iniciarCheckoutMercadoPago: async (idVenta, authToken) => {
            estado.checkoutOnline.push({ idVenta, token: authToken });
        },
        alert: mensaje => estado.alertas.push(mensaje),
        console: { error: () => {} },
        fetch: async (url, opciones) => {
            estado.fetch.push({ url, opciones });
            if (url === '/api/pagos/estado') {
                return {
                    ok: true,
                    json: async () => ({ configurado: true, simulacion: true })
                };
            }
            return {
                ok: true,
                json: async () => ({ idVenta: 77, total: 1000 })
            };
        }
    };

    vm.createContext(contexto);
    vm.runInContext(extraerProcesarCompra(), contexto);

    return { estado, ejecutar: (metodo, argumentos = []) => contexto.procesarCompraConMetodo(metodo, ...argumentos) };
}

test('procesarCompraConMetodo envía el payload exacto esperado por POST /api/ventas', async () => {
    const env = crearEntorno({
        carrito: [{ idProducto: 5, cantidad: 2 }]
    });

    await env.ejecutar('EFECTIVO');

    assert.equal(env.estado.fetch.length, 1);
    const { url, opciones } = env.estado.fetch[0];

    assert.equal(url, '/api/ventas');
    assert.equal(opciones.method, 'POST');
    assert.equal(opciones.headers['Content-Type'], 'application/json');
    assert.equal(opciones.headers.Authorization, 'Bearer jwt-cliente');

    const payload = JSON.parse(opciones.body);
    assert.deepEqual(payload, {
        metodoPago: 'EFECTIVO',
        estado: 'Pendiente',
        detalles: [{ idProducto: 5, cantidad: 2 }]
    });
    assert.equal('idCliente' in payload, false);
    assert.equal('confirmPassword' in payload, false);

    assert.equal(env.estado.carritoVaciado, 1);
    assert.equal(env.estado.confirmaciones.length, 1);
    assert.equal(env.estado.confirmaciones[0].idVenta, 77);
    assert.equal(env.estado.refrescosCatalogo, 1);
});

test('procesarCompraConMetodo redirige los métodos online al checkout de Mercado Pago', async () => {
    const env = crearEntorno({
        carrito: [{ idProducto: 9, cantidad: 1 }]
    });

    await env.ejecutar('MERCADO_PAGO_CREDITO');

    assert.equal(env.estado.fetch.length, 2);
    assert.equal(env.estado.fetch[0].url, '/api/pagos/estado');

    const postVenta = env.estado.fetch.find(f => f.url === '/api/ventas');
    assert.ok(postVenta, 'Debe existir POST /api/ventas');
    assert.equal(JSON.parse(postVenta.opciones.body).metodoPago, 'MERCADO_PAGO_CREDITO');
    assert.deepEqual(env.estado.checkoutOnline, [{ idVenta: 77, token: 'jwt-cliente' }]);
    // El flujo online redirige a Mercado Pago (recarga al volver); no refresca en página.
    assert.equal(env.estado.refrescosCatalogo, 0);
});

test('la confirmación post-compra abre Mi Perfil por encima de la landing', () => {
    const inicioConfirmacion = FUENTE.indexOf('function mostrarConfirmacionCompra');
    const finConfirmacion = FUENTE.indexOf('// --- Autenticación y Control de Sesión ---');
    const bloqueConfirmacion = FUENTE.slice(inicioConfirmacion, finConfirmacion);

    assert.ok(inicioConfirmacion >= 0 && finConfirmacion > inicioConfirmacion);
    assert.match(
        bloqueConfirmacion,
        /mostrarLandingPage\(false\);[\s\S]*abrirModalMiPerfil\(\);/
    );

    const inicioPerfil = FUENTE.indexOf('async function abrirModalMiPerfil');
    const finPerfil = FUENTE.indexOf('async function ejecutarCambiarPassword');
    const bloquePerfil = FUENTE.slice(inicioPerfil, finPerfil);

    assert.ok(inicioPerfil >= 0 && finPerfil > inicioPerfil);
    assert.match(bloquePerfil, /mostrarLandingPage\(false\);/);
});

test('procesarCompraConMetodo nunca ejecuta POST /api/ventas sin sesión de cliente', async () => {
    const env = crearEntorno({ token: null, rol: null, carrito: [{ idProducto: 1, cantidad: 1 }] });

    await env.ejecutar('EFECTIVO');

    assert.equal(env.estado.fetch.length, 0);
    assert.equal(env.estado.carritoVaciado, 0);
});

test('procesarCompraConMetodo bloquea envíos concurrentes para no duplicar ventas', async () => {
    const env = crearEntorno({ carrito: [{ idProducto: 5, cantidad: 1 }] });

    const primero = env.ejecutar('EFECTIVO');
    const segundo = env.ejecutar('EFECTIVO');
    await Promise.all([primero, segundo]);

    const ventas = env.estado.fetch.filter(f => f.url === '/api/ventas');
    assert.equal(ventas.length, 1);
    assert.equal(env.estado.carritoVaciado, 1);
});
