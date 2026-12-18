const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const STATIC = path.join(__dirname, '..', '..', 'main', 'resources', 'static');
const APP_JS = fs.readFileSync(path.join(STATIC, 'app.js'), 'utf8');
const MODAL_PAGO_JS = fs.readFileSync(path.join(STATIC, 'modal_pago.js'), 'utf8');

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

function crearEntorno({ carrito = [] } = {}) {
    const storage = new Map();
    const sesionStorage = new Map();
    sesionStorage.set('sintaxis_token', 'jwt-cliente');
    sesionStorage.set('sintaxis_rol', 'ROLE_CLIENTE');
    sesionStorage.set('sintaxis_sesion_expira', String(Date.now() + 300000));
    sesionStorage.set('sintaxis_idCliente', '42');
    if (carrito.length) storage.set('carrito_42', JSON.stringify(carrito));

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

    const contexto = {
        window: {
            addEventListener: () => {},
            removeEventListener: () => {},
            history: { replaceState: () => {} },
            location: { search: '', pathname: '/' },
            fetch: async () => ({ ok: false, status: 200, json: async () => ({}) })
        },
        document: documentObj,
        localStorage,
        sessionStorage,
        fetch: async () => ({ ok: false, status: 200, json: async () => ({}) }),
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
        marcadores: { revision: 0, pago: 0 },
        Date,
        Promise
    };

    vm.createContext(contexto);
    vm.runInContext(APP_JS, contexto);
    vm.runInContext(MODAL_PAGO_JS, contexto);

    return {
        contexto,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

test('finalizarCompra abre la revisión de compra y no el pago directamente', () => {
    const env = crearEntorno({ carrito: [{ idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 }] });

    env.ejecutar('mostrarRevisionCompra = () => { marcadores.revision++; }; mostrarModalPago = () => { marcadores.pago++; };');
    env.ejecutar('finalizarCompra()');

    assert.equal(env.obtener('marcadores.revision'), 1);
    assert.equal(env.obtener('marcadores.pago'), 0);
});

test('etiquetaConfirmarRevision muestra el total en el botón de confirmación', () => {
    const env = crearEntorno();
    assert.equal(env.ejecutar('etiquetaConfirmarRevision(117000)'), 'Confirmar y pagar $117.000,00');
});

test('la revisión lista productos, cantidades y total correctos', () => {
    const env = crearEntorno({
        carrito: [
            { idProducto: 1, nombre: 'Celular', precio: 500, cantidad: 1 },
            { idProducto: 2, nombre: 'Accesorio', precio: 50, cantidad: 1 }
        ]
    });

    const detalle = env.ejecutar('construirDetalleRevisionHtml()');
    assert.match(detalle, /Celular/);
    assert.match(detalle, /Accesorio/);
    assert.match(detalle, /1 × \$500,00/);

    const resumen = env.ejecutar('construirResumenRevisionHtml()');
    assert.match(resumen, /Total a Pagar/);
    assert.match(resumen, /\$550,00/);
});
