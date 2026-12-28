const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

function extraerFuncion(inicio, fin) {
    const desde = FUENTE.indexOf(inicio);
    const hasta = FUENTE.indexOf(fin, desde + inicio.length);
    assert.ok(desde >= 0, `No se encontró ${inicio} en app.js`);
    assert.ok(hasta > desde, `No se encontró el límite ${fin} para ${inicio}`);
    return FUENTE.slice(desde, hasta);
}

function ejecutarActualizarMetricas(productos) {
    const metricTotal = { textContent: '0' };
    const metricActivos = { textContent: '0' };
    const contexto = {
        document: {
            getElementById: id => {
                if (id === 'metric-total') return metricTotal;
                if (id === 'metric-activos') return metricActivos;
                return null;
            }
        }
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('function actualizarMetricas', 'function actualizarContadorStockCritico'), contexto);
    contexto.actualizarMetricas(productos);
    return { total: metricTotal.textContent, activos: metricActivos.textContent };
}

test('actualizarMetricas muestra guion cuando el payload público no incluye activo', () => {
    const resultado = ejecutarActualizarMetricas([
        { idProducto: 1, nombre: 'Público 1', precio: 100, stock: 3 },
        { idProducto: 2, nombre: 'Público 2', precio: 200, stock: 5 }
    ]);

    assert.deepEqual(resultado, { total: 2, activos: '—' });
});

test('actualizarMetricas conserva el conteo real de activos para ADMIN', () => {
    const resultado = ejecutarActualizarMetricas([
        { idProducto: 1, nombre: 'Activo', activo: true },
        { idProducto: 2, nombre: 'Inactivo', activo: false },
        { idProducto: 3, nombre: 'Activo 2', activo: true }
    ]);

    assert.deepEqual(resultado, { total: 3, activos: 2 });
});

test('actualizarMetricas muestra 0 cuando el catálogo está vacío', () => {
    const resultado = ejecutarActualizarMetricas([]);

    assert.deepEqual(resultado, { total: 0, activos: 0 });
});
