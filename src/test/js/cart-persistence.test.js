const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

function crearElemento(extra = {}) {
    return {
        style: {},
        dataset: {},
        classList: { add: () => {}, remove: () => {}, contains: () => false },
        innerHTML: '',
        textContent: '',
        value: '',
        checked: false,
        offsetWidth: 0,
        appendChild: () => {},
        addEventListener: () => {},
        removeEventListener: () => {},
        querySelector: () => null,
        querySelectorAll: () => [],
        focus: () => {},
        reset: () => {},
        ...extra
    };
}

function crearEntorno({ token = 'jwt-cliente', rol = 'ROLE_CLIENTE', carrito = null } = {}) {
    const storage = new Map();
    const sesionStorage = new Map();
    if (token) {
        sesionStorage.set('sintaxis_token', token);
        sesionStorage.set('sintaxis_sesion_expira', String(Date.now() + 300000));
    }
    if (rol) sesionStorage.set('sintaxis_rol', rol);
    sesionStorage.set('sintaxis_idCliente', '42');
    sesionStorage.set('sintaxis_email', 'cliente@test.com');
    if (carrito !== null) storage.set('carrito_42', JSON.stringify(carrito));

    const elementos = {};
    const getElemento = id => {
        if (!elementos[id]) elementos[id] = crearElemento();
        return elementos[id];
    };

    const documentObj = {
        hidden: false,
        body: crearElemento(),
        addEventListener: () => {},
        removeEventListener: () => {},
        getElementById: getElemento,
        createElement: () => crearElemento(),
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

    const fetchStub = async () => ({ ok: false, status: 200, json: async () => ({}) });
    const windowObj = {
        addEventListener: () => {},
        removeEventListener: () => {},
        history: { replaceState: () => {} },
        location: { search: '', pathname: '/' },
        fetch: fetchStub
    };

    const contexto = {
        window: windowObj,
        document: documentObj,
        localStorage,
        sessionStorage,
        fetch: fetchStub,
        URLSearchParams,
        console: { error: () => {}, warn: () => {}, log: () => {} },
        setTimeout: () => 1,
        clearTimeout: () => {},
        setInterval: () => 1,
        clearInterval: () => {},
        alert: () => {},
        confirm: () => true,
        mostrarToast: () => {},
        requestAnimationFrame: fn => fn(),
        categoriaActiva: 'todos',
        subcategoriaActiva: 'Todas',
        celularesGlobal: [],
        accesoriosGlobal: [],
        ventasClienteCache: {},
        ventasAdminCache: {},
        Date,
        Promise
    };

    vm.createContext(contexto);
    vm.runInContext(FUENTE, contexto);

    return {
        storage,
        sesionStorage,
        elementos,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

function carritoActual(env) {
    return JSON.parse(env.obtener('JSON.stringify(carrito)'));
}

test('agregar 2 productos distintos -> recarga -> exactamente 2 items con cantidad 1 y total correcto', () => {
    const env = crearEntorno();

    env.ejecutar('agregarAlCarrito({ idProducto: 1, nombre: "Celular", precio: 500, stock: 10 })');
    env.ejecutar('agregarAlCarrito({ idProducto: 2, nombre: "Accesorio", precio: 50, stock: 10 })');

    const items = carritoActual(env);
    assert.equal(items.length, 2);
    assert.deepEqual(items.map(i => i.cantidad), [1, 1]);

    // Simular recarga con el carrito persistido.
    const recargado = crearEntorno({ carrito: JSON.parse(env.storage.get('carrito_42')) });
    const itemsRecargado = carritoActual(recargado);
    assert.equal(itemsRecargado.length, 2);
    assert.deepEqual(itemsRecargado.map(i => i.cantidad), [1, 1]);
    assert.equal(recargado.obtener('calcularResumenCarrito(carrito, false).total'), 550);
});

test('eliminar un item -> recarga -> el item permanece eliminado', () => {
    const env = crearEntorno();
    env.ejecutar('agregarAlCarrito({ idProducto: 1, nombre: "Celular", precio: 500, stock: 10 })');
    env.ejecutar('agregarAlCarrito({ idProducto: 2, nombre: "Accesorio", precio: 50, stock: 10 })');
    env.ejecutar('eliminarDelCarrito(1)');

    const items = carritoActual(env);
    assert.equal(items.length, 1);
    assert.equal(items[0].idProducto, 2);

    const recargado = crearEntorno({ carrito: JSON.parse(env.storage.get('carrito_42')) });
    assert.equal(carritoActual(recargado).length, 1);
    assert.equal(carritoActual(recargado)[0].idProducto, 2);
});

test('agregar el mismo item dos veces -> una sola entrada con cantidad 2 (sin duplicados)', () => {
    const env = crearEntorno();
    env.ejecutar('agregarAlCarrito({ idProducto: 7, nombre: "Funda", precio: 30, stock: 10 })');
    env.ejecutar('agregarAlCarrito({ idProducto: 7, nombre: "Funda", precio: 30, stock: 10 })');

    const items = carritoActual(env);
    assert.equal(items.length, 1);
    assert.equal(items[0].cantidad, 2);
    assert.equal(items[0].idProducto, 7);
});

test('IDs heredados string y duplicados se normalizan y fusionan al cargar', () => {
    const carritoLegado = [
        { idProducto: '5', nombre: 'A', precio: 10, cantidad: 1 },
        { idProducto: 5, nombre: 'A (actualizado)', precio: 12, cantidad: 2 },
        { idProducto: '5', nombre: 'A (inválido)', precio: 99, cantidad: 0 }
    ];
    const env = crearEntorno({ carrito: carritoLegado });

    const items = carritoActual(env);
    assert.equal(items.length, 1);
    assert.equal(items[0].idProducto, 5);
    assert.equal(items[0].cantidad, 3);
    // La última aparición válida define el precio.
    assert.equal(items[0].precio, 12);

    // La versión normalizada queda persistida en localStorage.
    const persistido = JSON.parse(env.storage.get('carrito_42'));
    assert.equal(persistido.length, 1);
    assert.equal(persistido[0].idProducto, 5);
});

test('la nota de auditoría del carrito muestra el total correcto', () => {
    const env = crearEntorno();
    env.ejecutar('agregarAlCarrito({ idProducto: 1, nombre: "Celular", precio: 500, stock: 10 })');
    env.ejecutar('agregarAlCarrito({ idProducto: 2, nombre: "Accesorio", precio: 50, stock: 10 })');

    assert.equal(env.elementos.cartAuditNotice.style.display, 'block');
    assert.equal(env.elementos.cartAuditTotal.textContent, '$550,00');
});

test('normalizarIdProducto unifica string numérico y número', () => {
    const env = crearEntorno();
    assert.equal(env.obtener('normalizarIdProducto("5")'), 5);
    assert.equal(env.obtener('normalizarIdProducto(5)'), 5);
    assert.equal(env.obtener('normalizarIdProducto("5") === normalizarIdProducto(5)'), true);
    assert.equal(env.obtener('normalizarIdProducto(null)'), null);
});
