const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

const CLAVES_AUTH = [
    'sintaxis_token',
    'sintaxis_rol',
    'sintaxis_role',
    'sintaxis_email',
    'sintaxis_user',
    'sintaxis_idCliente',
    'sintaxis_esVip',
    'sintaxis_puntos',
    'sintaxis_puntosParaVip',
    'sintaxis_sesion_expira',
    'sintaxis_session_expira'
];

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

function crearStorage(mapa) {
    return {
        getItem: clave => mapa.has(clave) ? mapa.get(clave) : null,
        setItem: (clave, valor) => mapa.set(clave, String(valor)),
        removeItem: clave => mapa.delete(clave),
        get length() { return mapa.size; },
        key: indice => Array.from(mapa.keys())[indice] ?? null
    };
}

function crearEntorno({ local = {}, sesion = {} } = {}) {
    const storage = new Map();
    const sesionStorageMap = new Map();
    for (const [clave, valor] of Object.entries(local)) {
        storage.set(clave, String(valor));
    }
    for (const [clave, valor] of Object.entries(sesion)) {
        sesionStorageMap.set(clave, String(valor));
    }

    const elementos = {};
    const getElemento = id => {
        if (!elementos[id]) elementos[id] = crearElemento();
        return elementos[id];
    };

    const documentListeners = new Map();
    const documentObj = {
        hidden: false,
        body: crearElemento(),
        addEventListener: (evento, fn) => {
            if (!documentListeners.has(evento)) documentListeners.set(evento, []);
            documentListeners.get(evento).push(fn);
        },
        removeEventListener: () => {},
        getElementById: getElemento,
        createElement: () => crearElemento(),
        querySelector: () => null,
        querySelectorAll: () => []
    };

    const localStorage = crearStorage(storage);
    const sessionStorage = crearStorage(sesionStorageMap);

    const fetchStub = async () => ({ ok: false, status: 200, json: async () => ({}) });
    const contexto = {
        window: {
            addEventListener: () => {},
            removeEventListener: () => {},
            history: { replaceState: () => {} },
            location: { search: '', pathname: '/' },
            fetch: fetchStub
        },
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

    function dispararDOMContentLoaded() {
        const listeners = documentListeners.get('DOMContentLoaded') || [];
        listeners.forEach(fn => fn());
    }

    return {
        storage,
        sesionStorageMap,
        elementos,
        dispararDOMContentLoaded,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

test('rol/usuario heredados en localStorage sin token -> no autenticado, claves huérfanas limpiadas y CTA de invitado', () => {
    const env = crearEntorno({
        local: {
            'sintaxis_role': 'CLIENTE',
            'sintaxis_user': 'elba@localhost.com',
            'sintaxis_rol': 'CLIENTE',
            'sintaxis_email': 'elba@localhost.com'
        }
    });

    env.dispararDOMContentLoaded();

    assert.equal(env.obtener('esClienteAutenticado()'), false);
    for (const clave of CLAVES_AUTH) {
        assert.equal(env.storage.has(clave), false, `la clave local ${clave} debería haberse limpiado`);
    }
    for (const clave of CLAVES_AUTH) {
        assert.equal(env.sesionStorageMap.has(clave), false, `la clave de sesión ${clave} no debería existir`);
    }
    assert.match(env.elementos['auth-action-container'].innerHTML, /Iniciar Sesión/);
});

test('logout limpia todas las claves de auth (sesión y remanentes locales) sin tocar el carrito', () => {
    const env = crearEntorno({
        sesion: {
            'sintaxis_token': 'jwt-cliente',
            'sintaxis_rol': 'ROLE_CLIENTE',
            'sintaxis_role': 'CLIENTE',
            'sintaxis_email': 'cliente@test.com',
            'sintaxis_user': 'cliente@test.com',
            'sintaxis_idCliente': '42',
            'sintaxis_esVip': 'false',
            'sintaxis_puntos': '120',
            'sintaxis_puntosParaVip': '200',
            'sintaxis_sesion_expira': String(Date.now() + 300000),
            'sintaxis_session_expira': String(Date.now() + 300000)
        },
        local: {
            'sintaxis_token': 'legacy-local-jwt',
            'sintaxis_rol': 'ROLE_CLIENTE',
            'sintaxis_role': 'CLIENTE',
            'sintaxis_email': 'legacy@test.com',
            'sintaxis_user': 'legacy@test.com',
            'sintaxis_idCliente': '99',
            'sintaxis_esVip': 'true',
            'sintaxis_puntos': '999',
            'sintaxis_puntosParaVip': '200',
            'sintaxis_sesion_expira': String(Date.now() + 300000),
            'sintaxis_session_expira': String(Date.now() + 300000),
            'carrito_42': JSON.stringify([{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }])
        }
    });

    env.ejecutar('limpiarAuthLocalStorage()');

    for (const clave of CLAVES_AUTH) {
        assert.equal(env.storage.has(clave), false, `la clave local ${clave} debería haberse limpiado`);
        assert.equal(env.sesionStorageMap.has(clave), false, `la clave de sesión ${clave} debería haberse limpiado`);
    }
    // El carrito del usuario NO debe ser eliminado por la limpieza de auth.
    assert.equal(env.storage.has('carrito_42'), true);
    assert.equal(JSON.parse(env.storage.get('carrito_42')).length, 1);
});

test('exigirClienteParaComprar sin sesión abre el login y retorna false', () => {
    const env = crearEntorno();

    const resultado = env.ejecutar('exigirClienteParaComprar(() => {})');

    assert.equal(resultado, false);
    assert.equal(env.elementos.loginModal.style.display, 'flex');
});

test('sesión válida en sessionStorage se restaura y migra el carrito legado solo si el id coincide', () => {
    const carrito = [
        { idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 },
        { idProducto: 2, nombre: 'Accesorio', precio: 50, cantidad: 1 }
    ];
    const env = crearEntorno({
        sesion: {
            'sintaxis_token': 'jwt-cliente',
            'sintaxis_rol': 'ROLE_CLIENTE',
            'sintaxis_email': 'cliente@test.com',
            'sintaxis_idCliente': '42',
            'sintaxis_sesion_expira': String(Date.now() + 300000)
        },
        local: {
            'sintaxis_idCliente': '42',
            'sintaxis_carrito': JSON.stringify(carrito)
        }
    });

    env.dispararDOMContentLoaded();

    assert.equal(env.obtener('esClienteAutenticado()'), true);
    assert.equal(env.elementos.loginModal.style.display, 'none');
    assert.match(env.elementos['auth-action-container'].innerHTML, /Cerrar Sesión/);
    assert.equal(env.storage.has('sintaxis_carrito'), false);
    assert.equal(env.storage.has('sintaxis_token'), false);
    assert.equal(env.storage.has('sintaxis_idCliente'), false);
    assert.equal(env.sesionStorageMap.get('sintaxis_token'), 'jwt-cliente');
    assert.deepEqual(JSON.parse(env.storage.get('carrito_42')), carrito);
    assert.equal(env.elementos['cart-badge'].textContent, 2);
});
