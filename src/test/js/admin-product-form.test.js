const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

const INICIO = 'async function guardarProductoAdmin';
const FIN = 'async function eliminarProductoAdmin';

function extraerGuardarProductoAdmin() {
    const desde = FUENTE.indexOf(INICIO);
    const hasta = FUENTE.indexOf(FIN);
    assert.ok(desde >= 0, 'No se encontró guardarProductoAdmin en app.js');
    assert.ok(hasta > desde, 'No se encontró el límite de guardarProductoAdmin en app.js');
    return FUENTE.slice(desde, hasta);
}

function construirElementos() {
    return {
        productFormErrorMsg: { textContent: '', style: { display: 'none' } },
        btnSubmitForm: { textContent: 'Guardar Producto', disabled: false },
        formProductId: { value: '' },
        formTipoProducto: { value: 'accesorio' },
        formNombre: { value: 'Cable USB-C' },
        formMarca: { value: 'Genérica' },
        formDescripcion: { value: 'Cable de carga' },
        formPrecio: { value: '1200' },
        formStock: { value: '10' },
        formStockMinimo: { value: '3' },
        formImagenUrl: { value: '' },
        formSubcategoriaAccesorio: { value: '' },
        formMaterial: { value: 'Plástico' },
        formColorAccesorio: { value: 'Negro' },
        formMarcasCompatibles: { value: 'iPhone, Samsung' },
        formEsOriginal: { checked: true }
    };
}

function crearEntorno({ fetchImpl } = {}) {
    const estado = { fetchCount: 0, alertas: [], modales: [], recargasProductos: 0, recargasAdmin: 0 };
    const elementos = construirElementos();

    const contexto = {
        sessionStorage: { getItem: clave => clave === 'sintaxis_token' ? 'jwt-admin' : null },
        document: {
            getElementById: id => {
                assert.ok(elementos[id] !== undefined, `Elemento no simulado: ${id}`);
                return elementos[id];
            }
        },
        alert: msg => estado.alertas.push(msg),
        console: { error: () => {} },
        toggleProductFormModal: abrir => estado.modales.push(abrir),
        cargarProductos: async () => { estado.recargasProductos++; },
        cargarProductosAdmin: () => { estado.recargasAdmin++; },
        fetch: fetchImpl || (async () => {
            estado.fetchCount++;
            return { ok: true, status: 201, json: async () => ({}) };
        })
    };

    vm.createContext(contexto);
    vm.runInContext(extraerGuardarProductoAdmin(), contexto);

    return {
        estado,
        elementos,
        ejecutar: () => contexto.guardarProductoAdmin({ preventDefault: () => {} })
    };
}

test('guardarProductoAdmin crea una sola vez y recarga el catálogo', async () => {
    const env = crearEntorno();

    await env.ejecutar();

    assert.equal(env.estado.fetchCount, 1);
    assert.equal(env.estado.alertas.length, 1);
    assert.match(env.estado.alertas[0], /creado con éxito/);
    assert.deepEqual(env.estado.modales, [false]);
    assert.equal(env.estado.recargasProductos, 1);
    assert.equal(env.estado.recargasAdmin, 1);
    assert.equal(env.elementos.btnSubmitForm.disabled, false);
});

test('guardarProductoAdmin deshabilita el botón mientras envía y lo rehabilita al terminar', async () => {
    let resolver;
    const env = crearEntorno({
        fetchImpl: async () => {
            env.estado.fetchCount++;
            return await new Promise(res => { resolver = res; });
        }
    });

    const promesa = env.ejecutar();
    assert.equal(env.elementos.btnSubmitForm.disabled, true);
    assert.equal(env.elementos.btnSubmitForm.textContent, 'Guardando...');

    resolver({ ok: true, status: 201, json: async () => ({}) });
    await promesa;

    assert.equal(env.elementos.btnSubmitForm.disabled, false);
    assert.equal(env.elementos.btnSubmitForm.textContent, 'Guardar Producto');
});

test('guardarProductoAdmin bloquea un segundo envío concurrente (sin duplicados)', async () => {
    let resolver;
    const env = crearEntorno({
        fetchImpl: async () => {
            env.estado.fetchCount++;
            return await new Promise(res => { resolver = res; });
        }
    });

    const primera = env.ejecutar();
    const segunda = env.ejecutar();
    await segunda;

    assert.equal(env.estado.fetchCount, 1);

    resolver({ ok: true, status: 201, json: async () => ({}) });
    await primera;

    assert.equal(env.estado.fetchCount, 1);
    assert.equal(env.elementos.btnSubmitForm.disabled, false);
});
