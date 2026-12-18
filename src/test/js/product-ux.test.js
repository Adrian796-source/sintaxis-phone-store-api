const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const INDEX_HTML = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'index.html');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');
const INDEX = fs.readFileSync(INDEX_HTML, 'utf8');

function extraerFuncion(nombre, siguiente) {
    const desde = FUENTE.indexOf(nombre);
    const hasta = FUENTE.indexOf(siguiente, desde + nombre.length);
    assert.ok(desde >= 0, `No se encontró ${nombre} en app.js`);
    assert.ok(hasta > desde, `No se encontró el límite ${siguiente} para ${nombre}`);
    return FUENTE.slice(desde, hasta);
}

function crearContexto(bloques) {
    const storage = new Map();
    const sesionStorage = new Map();
    sesionStorage.set('sintaxis_email', 'cliente@test.com');
    const contexto = {
        localStorage: {
            getItem: clave => storage.has(clave) ? storage.get(clave) : null,
            setItem: (clave, valor) => storage.set(clave, String(valor))
        },
        sessionStorage: {
            getItem: clave => sesionStorage.has(clave) ? sesionStorage.get(clave) : null,
            setItem: (clave, valor) => sesionStorage.set(clave, String(valor))
        },
        escapeHtml: str => String(str || '').replace(/[&<>'"]/g, tag => ({
            '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;'
        }[tag])),
        formatearMoneda: valor => '$' + Number(valor || 0).toFixed(2),
        formatearMetodoPago: metodo => metodo || 'Efectivo'
    };
    vm.createContext(contexto);
    vm.runInContext(bloques.join('\n'), contexto);
    return contexto;
}

const bloques = [
    'const DESCUENTO_VIP = 0.10;',
    extraerFuncion('function formatearMoneda', 'function calcularResumenCarrito'),
    extraerFuncion('function calcularResumenCarrito', 'function calcularProgresoVip'),
    extraerFuncion('function calcularProgresoVip', 'async function sincronizarEstadoVipCliente'),
    extraerFuncion('function aplicarFiltrosCatalogo', 'function filtrarProductos'),
    extraerFuncion('function formatearFechaRecibo', 'function calcularTotalesVenta'),
    extraerFuncion('function calcularTotalesVenta', 'function generarResumenDetallesVentaHtml'),
    extraerFuncion('function generarResumenDetallesVentaHtml', 'function generarReciboVentaHtml'),
    extraerFuncion('function generarReciboVentaHtml', 'function abrirReciboVenta')
];
const contexto = crearContexto(bloques);

test('el catálogo filtra por disponibilidad y ordena por precio', () => {
    const productos = [
        { nombre: 'Agotado', precio: 100, stock: 0, activo: true },
        { nombre: 'Barato', precio: 50, stock: 3, activo: true },
        { nombre: 'Caro', precio: 300, stock: 9, activo: true }
    ];

    const disponibles = contexto.aplicarFiltrosCatalogo(productos, { soloDisponibles: true });
    assert.deepEqual(disponibles.map(p => p.nombre), ['Barato', 'Caro']);

    const ascendente = contexto.aplicarFiltrosCatalogo(productos, { orden: 'precio-asc' });
    assert.deepEqual(ascendente.map(p => p.nombre), ['Barato', 'Agotado', 'Caro']);

    const descendente = contexto.aplicarFiltrosCatalogo(productos, { orden: 'precio-desc' });
    assert.deepEqual(descendente.map(p => p.nombre), ['Caro', 'Agotado', 'Barato']);
});

test('el resumen del carrito aplica el 10% VIP solo a clientes VIP', () => {
    const items = [
        { precio: 100, cantidad: 2 },
        { precio: 50, cantidad: 1 }
    ];

    const normal = contexto.calcularResumenCarrito(items, false);
    assert.equal(normal.subtotal, 250);
    assert.equal(normal.descuento, 0);
    assert.equal(normal.total, 250);

    const vip = contexto.calcularResumenCarrito(items, true);
    assert.equal(vip.subtotal, 250);
    assert.equal(vip.descuento, 25);
    assert.equal(vip.total, 225);
    assert.equal(vip.items, 3);
});

test('el progreso VIP calcula porcentaje y puntos restantes', () => {
    const parcial = contexto.calcularProgresoVip(40, 100);
    assert.equal(parcial.porcentaje, 40);
    assert.equal(parcial.faltan, 60);
    assert.equal(parcial.alcanzado, false);

    const completo = contexto.calcularProgresoVip(130, 100);
    assert.equal(completo.porcentaje, 100);
    assert.equal(completo.faltan, 0);
    assert.equal(completo.alcanzado, true);
});

test('el resumen itemizado muestra cantidades, precio unitario, subtotal y descuento VIP', () => {
    const html = contexto.generarResumenDetallesVentaHtml({
        subtotal: 1500,
        descuento: 150,
        total: 1350,
        detalles: [
            { productoNombre: 'Galaxy S24', cantidad: 1, precioUnitario: 1000, subtotalDetalle: 1000 },
            { nombreProducto: 'Funda', cantidad: 2, precioUnitario: 250, subtotalDetalle: 500 }
        ]
    });

    assert.match(html, /Producto/);
    assert.match(html, /Cant\./);
    assert.match(html, /Precio Unit\./);
    assert.match(html, /Subtotal/);
    assert.match(html, /Galaxy S24/);
    assert.match(html, /Funda/);
    assert.match(html, /Descuento VIP/);
    assert.match(html, /1350[,.]00/);
});

test('el recibo de Sintaxis muestra comprobante, productos y descuento VIP', () => {
    const html = contexto.generarReciboVentaHtml({
        idVenta: 42,
        fecha: '2026-12-05T10:00:00',
        estado: 'Pagada',
        metodoPago: 'MERCADO_PAGO_CREDITO',
        subtotal: 1000,
        descuento: 100,
        total: 900,
        nombreCliente: 'Ana',
        apellidoCliente: 'Gómez',
        detalles: [
            { nombreProducto: 'iPhone 15', cantidad: 1, precioUnitario: 1000, subtotalDetalle: 1000 }
        ]
    });

    assert.match(html, /Sintaxis/);
    assert.match(html, /#SIN-000042/);
    assert.match(html, /iPhone 15/);
    assert.match(html, /Descuento VIP/);
    assert.match(html, /\$900[,.]00/);
    assert.match(html, /Pagada/);
});

test('el storefront incluye el toggle de stock y el modal de recibo', () => {
    assert.match(INDEX, /id="filterInStock"/);
    assert.match(INDEX, /Solo con stock/);
    assert.match(INDEX, /id="receiptModal"/);
    assert.match(INDEX, /id="cartDiscountRow"/);
});

test('la confirmación post-compra y el panel admin usan el detalle itemizado', () => {
    const inicioConfirmacion = FUENTE.indexOf('function mostrarConfirmacionCompra');
    const finConfirmacion = FUENTE.indexOf('// --- Autenticación y Control de Sesión ---');
    const bloqueConfirmacion = FUENTE.slice(inicioConfirmacion, finConfirmacion);
    assert.match(bloqueConfirmacion, /generarResumenDetallesVentaHtml\(venta\)/);

    const inicioAdmin = FUENTE.indexOf('function renderizarTablaVentas');
    const finAdmin = FUENTE.indexOf('async function abrirDetalleVentaAdmin');
    const bloqueAdmin = FUENTE.slice(inicioAdmin, finAdmin);
    assert.match(bloqueAdmin, /data-action="ver-detalle-venta" data-venta-id="\$\{v\.idVenta\}"/);
});
