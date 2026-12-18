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
        classList: {
            add: () => {},
            remove: () => {},
            contains: () => false
        },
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

function crearEntorno({ token = null, rol = null, carrito = null } = {}) {
    const storage = new Map();
    const sesionStorage = new Map();
    if (token) {
        sesionStorage.set('sintaxis_token', token);
        sesionStorage.set('sintaxis_sesion_expira', String(Date.now() + 300000));
    }
    if (rol) sesionStorage.set('sintaxis_rol', rol);
    if (token) {
        sesionStorage.set('sintaxis_idCliente', '42');
        sesionStorage.set('sintaxis_email', 'cliente@test.com');
    }
    if (carrito !== null) storage.set('carrito_42', JSON.stringify(carrito));

    const elementos = {};
    const getElemento = id => {
        if (!elementos[id]) elementos[id] = crearElemento();
        return elementos[id];
    };

    const landingLoginUno = crearElemento({ dataset: { action: 'landing-login' }, textContent: 'Iniciar sesión' });
    const landingLoginDos = crearElemento({ dataset: { action: 'landing-login' }, textContent: 'Ya tengo cuenta' });
    const landingRegistroUno = crearElemento({ dataset: { action: 'landing-registro' }, textContent: 'Crear mi cuenta' });
    const landingRegistroDos = crearElemento({ dataset: { action: 'landing-registro' }, textContent: 'Quiero sumar puntos' });
    const botonesLanding = [landingLoginUno, landingLoginDos, landingRegistroUno, landingRegistroDos];

    const documentListeners = new Map();
    const windowListeners = new Map();
    const agregarListener = (mapa, evento, fn) => {
        if (!mapa.has(evento)) mapa.set(evento, []);
        mapa.get(evento).push(fn);
    };

    const documentObj = {
        hidden: false,
        body: crearElemento(),
        addEventListener: (evento, fn) => agregarListener(documentListeners, evento, fn),
        removeEventListener: () => {},
        getElementById: getElemento,
        querySelector: () => null,
        querySelectorAll: selector => {
            if (selector.includes('data-landing-auth-cta')) {
                return botonesLanding.filter(b => b.dataset.landingAuthCta);
            }
            if (selector.includes('landing-login')) {
                return botonesLanding.filter(b => b.dataset.action === 'landing-login' || b.dataset.action === 'landing-registro');
            }
            return [];
        }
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
        addEventListener: (evento, fn) => agregarListener(windowListeners, evento, fn),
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

    function dispararDOMContentLoaded() {
        const listeners = documentListeners.get('DOMContentLoaded') || [];
        listeners.forEach(fn => fn());
    }

    return {
        storage,
        sesionStorage,
        elementos,
        botonesLanding,
        windowObj,
        dispararDOMContentLoaded,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

test('al recargar con sesión persistida restaura auth, oculta login y conserva el carrito', () => {
    const carrito = [
        { idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 },
        { idProducto: 2, nombre: 'Accesorio', precio: 50, cantidad: 1 }
    ];
    const env = crearEntorno({ token: 'jwt-cliente', rol: 'CLIENTE', carrito });

    env.dispararDOMContentLoaded();

    assert.equal(env.sesionStorage.get('sintaxis_token'), 'jwt-cliente');
    assert.equal(env.sesionStorage.get('sintaxis_rol'), 'ROLE_CLIENTE');
    assert.equal(env.storage.has('sintaxis_token'), false);
    assert.equal(env.storage.has('sintaxis_rol'), false);
    assert.equal(env.obtener('esClienteAutenticado()'), true);

    assert.equal(env.elementos.loginModal.style.display, 'none');
    assert.match(env.elementos['auth-action-container'].innerHTML, /Cerrar Sesión/);
    assert.match(env.elementos['auth-action-container'].innerHTML, /Mi Perfil/);

    assert.deepEqual(JSON.parse(env.storage.get('carrito_42')), carrito);
    assert.equal(env.elementos['cart-badge'].textContent, 2);

    for (const boton of env.botonesLanding.filter(b => b.dataset.landingAuthCta === 'login')) {
        assert.equal(boton.dataset.action, 'abrir-perfil');
        assert.equal(boton.textContent, '👤 Mi Perfil');
    }
    for (const boton of env.botonesLanding.filter(b => b.dataset.landingAuthCta === 'registro')) {
        assert.equal(boton.dataset.action, 'landing-catalogo');
        assert.equal(boton.textContent, '🛍️ Ver catálogo');
    }
});

test('el modal de login no se abre si ya existe una sesión persistida', () => {
    const env = crearEntorno({ token: 'jwt-cliente', rol: 'ROLE_CLIENTE' });

    env.ejecutar('toggleLoginModal(true)');

    assert.equal(env.elementos.loginModal.style.display, 'none');
});

test('al cerrar sesión se limpia el estado y se restauran los CTA de login de la landing', () => {
    const env = crearEntorno({ token: 'jwt-cliente', rol: 'ROLE_CLIENTE' });

    env.ejecutar('limpiarSesionLocal()');

    assert.equal(env.storage.has('sintaxis_token'), false);
    assert.equal(env.storage.has('sintaxis_rol'), false);
    assert.match(env.elementos['auth-action-container'].innerHTML, /Iniciar Sesión/);

    for (const boton of env.botonesLanding.filter(b => b.dataset.landingAuthCta === 'login')) {
        assert.equal(boton.dataset.action, 'landing-login');
    }
    for (const boton of env.botonesLanding.filter(b => b.dataset.landingAuthCta === 'registro')) {
        assert.equal(boton.dataset.action, 'landing-registro');
    }

    env.ejecutar('toggleLoginModal(true)');
    assert.equal(env.elementos.loginModal.style.display, 'flex');
});
