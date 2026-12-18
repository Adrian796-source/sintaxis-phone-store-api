const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const STATIC = path.join(__dirname, '..', '..', 'main', 'resources', 'static');
const APP_JS = fs.readFileSync(path.join(STATIC, 'app.js'), 'utf8');
const MODAL_PAGO_JS = fs.readFileSync(path.join(STATIC, 'modal_pago.js'), 'utf8');
const SIMULATED_JS = fs.readFileSync(path.join(STATIC, 'simulated-checkout.js'), 'utf8');

function crearElemento(extra = {}) {
    return {
        style: {},
        dataset: {},
        classList: { add: () => {}, remove: () => {}, contains: () => false },
        innerHTML: '',
        textContent: '',
        value: '',
        checked: false,
        disabled: false,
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

function crearEntorno({ local = {}, sesion = {}, fetchImpl = null } = {}) {
    const storage = new Map();
    const sesionStorage = new Map();
    for (const [clave, valor] of Object.entries(local)) storage.set(clave, String(valor));
    for (const [clave, valor] of Object.entries(sesion)) sesionStorage.set(clave, String(valor));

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

    const localStorage = crearStorage(storage);
    const sessionStorage = crearStorage(sesionStorage);

    const fetchStub = async (url, opciones) => {
        if (typeof fetchImpl === 'function') {
            const respuesta = await fetchImpl(url, opciones);
            if (respuesta) return respuesta;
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
    vm.runInContext(APP_JS, contexto);

    return {
        storage,
        sesionStorage,
        elementos,
        elemento: id => getElemento(id),
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

function todosLosValores(storage, sesionStorage) {
    return [...storage.entries(), ...sesionStorage.entries()]
        .map(([clave, valor]) => `${clave}=${valor}`)
        .join('\n');
}

test('el token y la sesión se guardan solo en sessionStorage y se purgan claves legadas de localStorage', () => {
    const env = crearEntorno({
        local: {
            'sintaxis_token': 'jwt-legado',
            'sintaxis_rol': 'ROLE_CLIENTE',
            'sintaxis_role': 'CLIENTE',
            'sintaxis_email': 'legado@test.com',
            'sintaxis_user': 'legado@test.com',
            'sintaxis_idCliente': '42',
            'sintaxis_esVip': 'true',
            'sintaxis_puntos': '50',
            'sintaxis_sesion_expira': String(Date.now() + 300000),
            'sintaxis_session_expira': String(Date.now() + 300000)
        }
    });

    assert.equal(env.storage.has('sintaxis_token'), false);
    assert.equal(env.storage.has('sintaxis_rol'), false);
    assert.equal(env.storage.has('sintaxis_idCliente'), false);
    assert.equal(env.storage.has('sintaxis_sesion_expira'), false);
    assert.equal(env.storage.has('sintaxis_session_expira'), false);
    assert.equal(env.obtener('esClienteAutenticado()'), false);
});

test('login exitoso guarda auth en sessionStorage y migra carrito legado solo si el idCliente coincide', async () => {
    const carrito = [
        { idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 },
        { idProducto: 2, nombre: 'Accesorio', precio: 50, cantidad: 2 }
    ];
    const env = crearEntorno({
        local: {
            'sintaxis_idCliente': '42',
            'sintaxis_carrito': JSON.stringify(carrito)
        },
        fetchImpl: async url => {
            if (url === '/api/auth/login') {
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        token: 'jwt-session-42',
                        rol: 'ROLE_CLIENTE',
                        email: 'cliente42@test.com',
                        idCliente: 42,
                        esVip: false,
                        puntosAcumulados: 10
                    })
                };
            }
            return null;
        }
    });

    // Antes del login: el carrito legado no se muestra ni se asocia a nadie.
    assert.equal(env.storage.has('sintaxis_carrito'), true);
    assert.equal(env.storage.has('carrito_42'), false);
    assert.equal(env.obtener('JSON.stringify(carrito)'), '[]');
    assert.equal(env.elementos['cart-badge'].textContent, 0);

    env.elemento('loginEmail').value = 'cliente42@test.com';
    env.elemento('loginPassword').value = 'Secreta123!';
    await env.ejecutar('ejecutarLogin({ preventDefault: () => {} })');

    assert.equal(env.sesionStorage.get('sintaxis_token'), 'jwt-session-42');
    assert.equal(env.sesionStorage.get('sintaxis_rol'), 'ROLE_CLIENTE');
    assert.equal(env.sesionStorage.get('sintaxis_idCliente'), '42');
    assert.equal(typeof env.sesionStorage.get('sintaxis_sesion_expira'), 'string');
    for (const clave of ['sintaxis_token', 'sintaxis_rol', 'sintaxis_email', 'sintaxis_idCliente',
        'sintaxis_esVip', 'sintaxis_puntos', 'sintaxis_sesion_expira']) {
        assert.equal(env.storage.has(clave), false, `auth no debe persistirse en localStorage: ${clave}`);
    }
    assert.equal(env.storage.has('sintaxis_carrito'), false);
    assert.deepEqual(JSON.parse(env.storage.get('carrito_42')), carrito);
    assert.deepEqual(JSON.parse(env.obtener('JSON.stringify(carrito)')), carrito);
    assert.equal(env.elementos['cart-badge'].textContent, 3);
});

test('el carrito legado se descarta si el usuario autenticado no coincide o el dueño es desconocido', async () => {
    for (const idLegado of ['42', null]) {
        const local = { 'sintaxis_carrito': JSON.stringify([{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }]) };
        if (idLegado !== null) local['sintaxis_idCliente'] = idLegado;

        const env = crearEntorno({
            local,
            fetchImpl: async url => {
                if (url === '/api/auth/login') {
                    return {
                        ok: true,
                        status: 200,
                        json: async () => ({
                            token: 'jwt-session-99',
                            rol: 'ROLE_CLIENTE',
                            email: 'cliente99@test.com',
                            idCliente: 99
                        })
                    };
                }
                return null;
            }
        });
        env.elemento('loginEmail').value = 'cliente99@test.com';
        env.elemento('loginPassword').value = 'Secreta123!';
        await env.ejecutar('ejecutarLogin({ preventDefault: () => {} })');

        assert.equal(env.sesionStorage.get('sintaxis_idCliente'), '99');
        assert.equal(env.storage.has('sintaxis_carrito'), false);
        assert.equal(env.storage.has('carrito_99'), false);
        assert.equal(env.storage.has('carrito_42'), false);
        assert.equal(env.obtener('JSON.stringify(carrito)'), '[]');
        assert.equal(env.elementos['cart-badge'].textContent, 0);
    }
});

test('el carrito solo persiste campos de producto y descarta cualquier dato de pago inyectado', () => {
    const carritoContaminado = [{
        idProducto: 7,
        nombre: 'Celular',
        precio: 900,
        cantidad: 1,
        stock: 5,
        imagenUrl: 'https://cdn.test/celular.png',
        cardNumber: 'NUMERO-TARJETA-FALSO',
        cvv: 'CVV-FALSO',
        expiry: '12/30',
        titular: 'TITULAR FALSO',
        paymentToken: 'TOKEN-PAGO-FALSO',
        cbu: 'CBU-FALSO'
    }];
    const env = crearEntorno({
        sesion: {
            'sintaxis_token': 'jwt-42',
            'sintaxis_rol': 'ROLE_CLIENTE',
            'sintaxis_email': 'cliente42@test.com',
            'sintaxis_idCliente': '42',
            'sintaxis_sesion_expira': String(Date.now() + 300000)
        },
        local: {
            'carrito_42': JSON.stringify(carritoContaminado),
            'sintaxis_brand_42': 'VISA',
            'sintaxis_brand_99': 'MASTERCARD',
            'sintaxis_card_42': 'NUMERO-TARJETA-FALSO',
            'sintaxis_cvv_42': 'CVV-FALSO'
        }
    });

    const persistido = JSON.parse(env.storage.get('carrito_42'));
    assert.deepEqual(persistido, [{
        idProducto: 7,
        nombre: 'Celular',
        precio: 900,
        cantidad: 1,
        stock: 5,
        imagenUrl: 'https://cdn.test/celular.png'
    }]);
    assert.deepEqual(JSON.parse(env.obtener('JSON.stringify(carrito)')), persistido);

    const volcado = todosLosValores(env.storage, env.sesionStorage);
    for (const marcador of ['NUMERO-TARJETA-FALSO', 'CVV-FALSO', '12/30', 'TITULAR FALSO',
        'TOKEN-PAGO-FALSO', 'CBU-FALSO', 'sintaxis_brand_', 'sintaxis_card_', 'sintaxis_cvv_']) {
        assert.equal(volcado.includes(marcador), false, `no debe persistirse dato de pago: ${marcador}`);
    }
    assert.doesNotMatch(APP_JS, /localStorage\.(getItem|setItem|removeItem)\(\s*['"]sintaxis_brand_/);
});

test('una recarga dura en la misma pestaña conserva sesión y carrito, y los CTA públicos no cierran sesión', () => {
    const items = [{ idProducto: 3, nombre: 'Tablet', precio: 700, cantidad: 2 }];
    const env = crearEntorno({
        sesion: {
            'sintaxis_token': 'jwt-42',
            'sintaxis_rol': 'ROLE_CLIENTE',
            'sintaxis_email': 'cliente42@test.com',
            'sintaxis_idCliente': '42',
            'sintaxis_sesion_expira': String(Date.now() + 300000)
        },
        local: { 'carrito_42': JSON.stringify(items) }
    });

    assert.equal(env.obtener('esClienteAutenticado()'), true);
    assert.equal(env.elementos.loginModal.style.display, 'none');
    assert.deepEqual(JSON.parse(env.obtener('JSON.stringify(carrito)')), items);
    assert.equal(env.elementos['cart-badge'].textContent, 2);

    env.ejecutar('ejecutarAccionClick({ dataset: { action: "landing-catalogo", tab: "todos" } })');

    assert.equal(env.sesionStorage.get('sintaxis_token'), 'jwt-42');
    assert.equal(env.obtener('esClienteAutenticado()'), true);
    assert.deepEqual(JSON.parse(env.obtener('JSON.stringify(carrito)')), items);
    assert.equal(env.storage.has('carrito_42'), true);
});

test('sesión inválida sin rol limpia igualmente auth y carrito asociado antes de renderizar', () => {
    const env = crearEntorno({
        sesion: {
            'sintaxis_token': 'jwt-42',
            'sintaxis_idCliente': '42',
            'sintaxis_email': 'cliente42@test.com',
            'sintaxis_sesion_expira': String(Date.now() + 300000)
        },
        local: {
            'carrito_42': JSON.stringify([{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }])
        }
    });

    assert.equal(env.obtener('esClienteAutenticado()'), false);
    assert.equal(env.sesionStorage.has('sintaxis_token'), false);
    assert.equal(env.storage.has('carrito_42'), false);
    assert.equal(env.obtener('JSON.stringify(carrito)'), '[]');
    assert.equal(String(env.elementos['cart-badge'].textContent), '0');
    assert.match(env.elementos['auth-action-container'].innerHTML, /Iniciar Sesión/);
});

test('Mi Perfil sigue exigiendo autenticación', async () => {
    const env = crearEntorno();

    await env.ejecutar('abrirModalMiPerfil()');

    assert.equal(env.elemento('loginModal').style.display, 'flex');
    assert.equal(env.obtener('esClienteAutenticado()'), false);
});

test('pago y checkout no escriben datos de tarjeta en el almacenamiento del navegador', () => {
    assert.doesNotMatch(MODAL_PAGO_JS, /localStorage\.(getItem|setItem|removeItem)/);
    assert.doesNotMatch(MODAL_PAGO_JS, /sessionStorage\.(getItem|setItem|removeItem)/);
    assert.doesNotMatch(MODAL_PAGO_JS, /id="payCardNumber"|id="payCardCvv"|id="payCardExpiry"|id="payCardHolder"/);
    assert.doesNotMatch(SIMULATED_JS, /localStorage\./);
    assert.match(SIMULATED_JS, /sessionStorage\.getItem\('sintaxis_token'\)/);
});
