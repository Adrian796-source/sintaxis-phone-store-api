const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const STATIC = path.join(__dirname, '..', '..', 'main', 'resources', 'static');
const APP_JS = fs.readFileSync(path.join(STATIC, 'app.js'), 'utf8');
const MODAL_PAGO_JS = fs.readFileSync(path.join(STATIC, 'modal_pago.js'), 'utf8');

function crearNodo() {
    return {
        style: {},
        dataset: {},
        classList: { add() {}, remove() {}, contains() { return false; } },
        innerHTML: '',
        textContent: '',
        value: '',
        checked: false,
        disabled: false,
        id: '',
        listeners: {},
        children: [],
        _bySel: new Map(),
        removed: false,
        appendChild(c) { this.children.push(c); },
        addEventListener(t, fn) { this.listeners[t] = fn; },
        removeEventListener() {},
        querySelector(sel) {
            if (!this._bySel.has(sel)) this._bySel.set(sel, crearNodo());
            return this._bySel.get(sel);
        },
        querySelectorAll() { return []; },
        contains() { return true; },
        closest() { return this; },
        focus() {},
        reset() {},
        remove() { this.removed = true; }
    };
}

function crearEntorno({ carrito = [], esVip = false } = {}) {
    const storage = new Map();
    const sesionStorage = new Map();
    sesionStorage.set('sintaxis_token', 'jwt-cliente');
    sesionStorage.set('sintaxis_rol', 'ROLE_CLIENTE');
    sesionStorage.set('sintaxis_esVip', esVip ? 'true' : 'false');
    sesionStorage.set('sintaxis_sesion_expira', String(Date.now() + 300000));
    sesionStorage.set('sintaxis_idCliente', '42');
    if (carrito.length) storage.set('carrito_42', JSON.stringify(carrito));

    const body = crearNodo();
    const elementos = {};
    const documentObj = {
        hidden: false,
        body,
        addEventListener() {},
        removeEventListener() {},
        getElementById: id => elementos[id] || (elementos[id] = crearNodo()),
        createElement: tag => crearNodo(),
        querySelector: () => null,
        querySelectorAll: () => []
    };

    const localStorage = {
        getItem: clave => storage.has(clave) ? storage.get(clave) : null,
        setItem: (clave, valor) => storage.set(clave, String(valor)),
        removeItem: clave => storage.delete(clave)
    };
    const sessionStorage = {
        getItem: clave => sesionStorage.has(clave) ? sesionStorage.get(clave) : null,
        setItem: (clave, valor) => sesionStorage.set(clave, String(valor)),
        removeItem: clave => sesionStorage.delete(clave)
    };

    const contexto = {
        window: {
            addEventListener() {},
            removeEventListener() {},
            history: { replaceState() {} },
            location: { search: '', pathname: '/' },
            fetch: async () => ({ ok: false, status: 200, json: async () => ({}) })
        },
        document: documentObj,
        localStorage,
        sessionStorage,
        fetch: async () => ({ ok: false, status: 200, json: async () => ({}) }),
        URLSearchParams,
        console: { error() {}, warn() {}, log() {} },
        setTimeout: () => 1,
        clearTimeout() {},
        setInterval: () => 1,
        clearInterval() {},
        alert() {},
        confirm: () => true,
        mostrarToast() {},
        requestAnimationFrame: fn => fn(),
        categoriaActiva: 'todos',
        subcategoriaActiva: 'Todas',
        celularesGlobal: [],
        accesoriosGlobal: [],
        ventasClienteCache: {},
        ventasAdminCache: {},
        marcadores: { pago: 0 },
        Date,
        Promise
    };

    vm.createContext(contexto);
    vm.runInContext(APP_JS, contexto);
    vm.runInContext(MODAL_PAGO_JS, contexto);

    return {
        storage,
        body,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

function modalAbierto(env) {
    return env.body.children[env.body.children.length - 1];
}

test('el botón de confirmación queda deshabilitado hasta marcar el checkbox', () => {
    const env = crearEntorno({ carrito: [{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }] });

    env.ejecutar('mostrarRevisionCompra()');
    const modal = modalAbierto(env);
    const checkbox = modal._bySel.get('#reviewConfirmCheck');
    const confirm = modal._bySel.get('#reviewConfirmBtn') || modal._bySel.get('[data-review-action="confirmar"]');

    assert.ok(checkbox, 'debe existir el checkbox de confirmación');
    assert.equal(confirm.disabled, true);

    checkbox.checked = true;
    checkbox.listeners.change();
    assert.equal(confirm.disabled, false);
});

test('"Volver y editar" cierra la revisión sin modificar el carrito ni pasar al pago', () => {
    const carrito = [{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }];
    const env = crearEntorno({ carrito });
    env.ejecutar('mostrarModalPago = () => { marcadores.pago++; };');
    env.ejecutar('mostrarRevisionCompra()');

    const antes = env.storage.get('carrito_42');
    const modal = modalAbierto(env);
    modal.listeners.click({ target: { closest: () => ({ dataset: { reviewAction: 'volver-editar' } }) } });

    assert.equal(env.obtener('marcadores.pago'), 0);
    assert.equal(env.storage.get('carrito_42'), antes);
});

test('la revisión muestra el descuento VIP y el total en negrita correcto', () => {
    const env = crearEntorno({
        esVip: true,
        carrito: [{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }]
    });

    env.ejecutar('mostrarRevisionCompra()');
    const modal = modalAbierto(env);

    assert.match(modal.innerHTML, /Descuento VIP/);
    assert.match(modal.innerHTML, /Total a Pagar/);
    assert.match(modal.innerHTML, /\$450,00/);
});
