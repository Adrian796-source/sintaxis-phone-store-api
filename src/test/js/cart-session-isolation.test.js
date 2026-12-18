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

function crearEntorno({ storage = new Map(), sesionStorage = new Map(), fetchImpl = null } = {}) {
    const estado = { alerts: [], toasts: [] };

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

    const fetchStub = async (url, opciones) => {
        if (typeof fetchImpl === 'function') {
            const custom = await fetchImpl(url, opciones);
            if (custom) return custom;
        }
        if (String(url).includes('/api/pagos/estado')) {
            return { ok: true, status: 200, json: async () => ({ configurado: true, simulacion: true }) };
        }
        if (String(url) === '/api/ventas') {
            return { ok: true, status: 200, json: async () => ({ idVenta: 77, total: 1000 }) };
        }
        return { ok: false, status: 200, json: async () => ({}) };
    };

    const windowObj = {
        addEventListener: () => {},
        removeEventListener: () => {},
        history: { replaceState: () => {} },
        location: { search: '', pathname: '/', assign: () => {} },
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
        alert: mensaje => estado.alerts.push(mensaje),
        confirm: () => true,
        mostrarToast: (mensaje, tipo) => estado.toasts.push({ mensaje, tipo }),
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
        estado,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

function sembrarSesion(storage, { id, token, expira = Date.now() + 300000 } = {}) {
    storage.set('sintaxis_token', token);
    storage.set('sintaxis_rol', 'ROLE_CLIENTE');
    storage.set('sintaxis_email', `cliente${id}@test.com`);
    storage.set('sintaxis_idCliente', String(id));
    storage.set('sintaxis_sesion_expira', String(expira));
}

function carritoEnMemoria(env) {
    return JSON.parse(env.obtener('JSON.stringify(carrito)'));
}

test('el carrito del cliente A es invisible para el cliente B', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    storage.set('carrito_10', JSON.stringify([{ idProducto: 1, nombre: 'Celular A', precio: 500, cantidad: 2 }]));

    const envA = crearEntorno({ storage, sesionStorage });
    assert.equal(carritoEnMemoria(envA).length, 1);

    // B inicia sesión en el mismo navegador: solo debe ver su propia clave.
    sembrarSesion(sesionStorage, { id: 20, token: 'token-b' });
    const envB = crearEntorno({ storage, sesionStorage });

    assert.equal(carritoEnMemoria(envB).length, 0);
    assert.equal(envB.elementos['cart-badge'].textContent, 0);
    assert.equal(storage.get('carrito_10'), JSON.stringify([{ idProducto: 1, nombre: 'Celular A', precio: 500, cantidad: 2 }]));
});

test('el carrito se limpia incondicionalmente tras una venta exitosa', async () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    storage.set('carrito_10', JSON.stringify([{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }]));

    const env = crearEntorno({ storage, sesionStorage });
    env.ejecutar('mostrarConfirmacionCompra = () => {};');

    await env.ejecutar('procesarCompraConMetodo("EFECTIVO")');

    assert.equal(storage.has('carrito_10'), false);
    assert.equal(carritoEnMemoria(env).length, 0);
    assert.equal(env.elementos['cart-badge'].textContent, '0');
});

test('el carrito se conserva si falla la creación del pago online', async () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    const items = [{ idProducto: 3, nombre: 'Celular', precio: 800, cantidad: 1 }];
    storage.set('carrito_10', JSON.stringify(items));

    const env = crearEntorno({
        storage,
        sesionStorage,
        fetchImpl: async url => {
            const destino = String(url);
            if (destino === '/api/ventas') {
                return { ok: true, status: 200, json: async () => ({ idVenta: 88, total: 800 }) };
            }
            if (destino === '/api/pagos/crear-preferencia') {
                return { ok: false, status: 500, json: async () => ({ error: 'Timeout pasarela' }) };
            }
            return null;
        }
    });

    await env.ejecutar('procesarCompraConMetodo("MERCADO_PAGO_CREDITO")');

    assert.equal(storage.has('carrito_10'), true);
    assert.deepEqual(JSON.parse(storage.get('carrito_10')), items);
    assert.deepEqual(carritoEnMemoria(env), items);
});

test('si se corta la red al crear la preferencia el carrito también se preserva', async () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    const items = [{ idProducto: 4, nombre: 'Tablet', precio: 900, cantidad: 1 }];
    storage.set('carrito_10', JSON.stringify(items));

    const env = crearEntorno({
        storage,
        sesionStorage,
        fetchImpl: async url => {
            const destino = String(url);
            if (destino === '/api/ventas') {
                return { ok: true, status: 200, json: async () => ({ idVenta: 89, total: 900 }) };
            }
            if (destino === '/api/pagos/crear-preferencia') {
                throw new Error('network timeout');
            }
            return null;
        }
    });

    await env.ejecutar('procesarCompraConMetodo("MERCADO_PAGO_QR")');

    assert.deepEqual(JSON.parse(storage.get('carrito_10')), items);
    assert.deepEqual(carritoEnMemoria(env), items);
});

test('agregar dos veces el mismo producto incrementa cantidad sin duplicar líneas', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    const env = crearEntorno({ storage, sesionStorage });

    env.ejecutar('agregarAlCarrito({ idProducto: 7, nombre: "Funda", precio: 30, stock: 10 })');
    env.ejecutar('agregarAlCarrito({ idProducto: 7, nombre: "Funda", precio: 30, stock: 10 })');

    const items = carritoEnMemoria(env);
    assert.equal(items.length, 1);
    assert.equal(items[0].cantidad, 2);
    assert.deepEqual(JSON.parse(storage.get('carrito_10')), items);
});

test('una sesión expirada no se restaura y limpia auth y carrito antes de renderizar', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'stale-token', expira: Date.now() - 1000 });
    storage.set('carrito_10', JSON.stringify([{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }]));

    const env = crearEntorno({ storage, sesionStorage });

    assert.equal(sesionStorage.has('sintaxis_token'), false);
    assert.equal(sesionStorage.has('sintaxis_rol'), false);
    assert.equal(sesionStorage.has('sintaxis_idCliente'), false);
    assert.equal(sesionStorage.has('sintaxis_email'), false);
    assert.equal(sesionStorage.has('sintaxis_sesion_expira'), false);
    assert.equal(env.obtener('esClienteAutenticado()'), false);
    assert.match(env.elementos['auth-action-container'].innerHTML, /Iniciar Sesión/);
    assert.equal(env.elementos['cart-badge'].textContent, '0');
    assert.equal(storage.has('carrito_10'), false);
});

test('una sesión sin timestamp de expiración (stale legacy) no se restaura', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sesionStorage.set('sintaxis_token', 'old-token');
    sesionStorage.set('sintaxis_rol', 'ROLE_CLIENTE');
    sesionStorage.set('sintaxis_idCliente', '10');

    const env = crearEntorno({ storage, sesionStorage });

    assert.equal(sesionStorage.has('sintaxis_token'), false);
    assert.equal(env.obtener('esClienteAutenticado()'), false);
    assert.match(env.elementos['auth-action-container'].innerHTML, /Iniciar Sesión/);
});

test('sesión vigente y carrito sobreviven a una recarga dura del mismo usuario', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    const items = [
        { idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 },
        { idProducto: 2, nombre: 'Accesorio', precio: 50, cantidad: 1 }
    ];
    storage.set('carrito_10', JSON.stringify(items));

    const env = crearEntorno({ storage, sesionStorage });

    assert.equal(env.obtener('esClienteAutenticado()'), true);
    assert.deepEqual(carritoEnMemoria(env), items);
    assert.equal(env.elementos['cart-badge'].textContent, 2);
    assert.equal(env.elementos.loginModal.style.display, 'none');
    assert.match(env.elementos['auth-action-container'].innerHTML, /Cerrar Sesión/);
    assert.deepEqual(JSON.parse(storage.get('carrito_10')), items);
});

test('migra la clave global legada carrito solo tras autenticación con id coincidente', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    storage.set('sintaxis_idCliente', '10');
    const items = [{ idProducto: 5, nombre: 'Legacy', precio: 100, cantidad: 3 }];
    storage.set('carrito', JSON.stringify(items));

    const env = crearEntorno({ storage, sesionStorage });

    assert.equal(storage.has('carrito'), false);
    assert.equal(storage.has('sintaxis_carrito'), false);
    assert.equal(storage.has('sintaxis_idCliente'), false);
    assert.deepEqual(JSON.parse(storage.get('carrito_10')), items);
    assert.deepEqual(carritoEnMemoria(env), items);
});

test('logout limpia el carrito en memoria y la clave persistida del usuario', () => {
    const storage = new Map();
    const sesionStorage = new Map();
    sembrarSesion(sesionStorage, { id: 10, token: 'token-a' });
    storage.set('carrito_10', JSON.stringify([{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }]));

    const env = crearEntorno({ storage, sesionStorage });
    env.ejecutar('limpiarSesionLocal()');

    assert.equal(carritoEnMemoria(env).length, 0);
    assert.equal(storage.has('carrito_10'), false);
    assert.equal(sesionStorage.has('sintaxis_token'), false);
    assert.match(env.elementos['auth-action-container'].innerHTML, /Iniciar Sesión/);
});
