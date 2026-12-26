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

function crearStorage() {
    const mapa = new Map();
    return {
        mapa,
        getItem: clave => mapa.has(clave) ? mapa.get(clave) : null,
        setItem: (clave, valor) => mapa.set(clave, String(valor)),
        removeItem: clave => mapa.delete(clave)
    };
}

test('esStockCritico devuelve false cuando falta stockMinimo y compara correctamente', () => {
    const contexto = { console };
    vm.createContext(contexto);
    vm.runInContext(
        extraerFuncion('function esStockCritico', 'function aplicarFiltrosCatalogo')
        + '\n' + extraerFuncion('function aplicarFiltrosCatalogo', 'function filtrarProductos'),
        contexto
    );

    assert.equal(contexto.esStockCritico({ stock: 2 }), false);
    assert.equal(contexto.esStockCritico({ stock: 0 }), false);
    assert.equal(contexto.esStockCritico({ stock: 2, stockMinimo: undefined }), false);
    assert.equal(contexto.esStockCritico({ stock: 2, stockMinimo: null }), false);
    assert.equal(contexto.esStockCritico({ stock: 2, stockMinimo: '' }), false);
    assert.equal(contexto.esStockCritico({ stock: 2, stockMinimo: 0 }), false);
    assert.equal(contexto.esStockCritico({ stock: 2, stockMinimo: 2 }), true);
    assert.equal(contexto.esStockCritico({ stock: 1, stockMinimo: 2 }), true);

    const productos = [
        { nombre: 'Publico sin minimo', stock: 1 },
        { nombre: 'Critico', stock: 2, stockMinimo: 3 },
        { nombre: 'Limite', stock: 3, stockMinimo: 3 },
        { nombre: 'Normal', stock: 10, stockMinimo: 3 }
    ];
    const criticos = contexto.aplicarFiltrosCatalogo(productos, { estado: 'stock-bajo' });
    assert.deepEqual(criticos.map(p => p.nombre), ['Critico', 'Limite']);
});

test('el badge de stock bajo usa esStockCritico y no marca productos sin stockMinimo', () => {
    const contexto = {
        escapeHtml: str => String(str || ''),
        obtenerNombreSubcategoria: () => ''
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('function esStockCritico', 'function aplicarFiltrosCatalogo'), contexto);
    vm.runInContext(extraerFuncion('function crearTarjetaProducto', 'function actualizarMetricas'), contexto);

    const sinMinimo = contexto.crearTarjetaProducto({ idProducto: 1, nombre: 'Publico', precio: 10, stock: 1, _tipo: 'accesorio' });
    assert.doesNotMatch(sinMinimo, /Stock Bajo/);

    const critico = contexto.crearTarjetaProducto({ idProducto: 2, nombre: 'Critico', precio: 10, stock: 2, stockMinimo: 3, _tipo: 'accesorio' });
    assert.match(critico, /Stock Bajo/);

    const agotado = contexto.crearTarjetaProducto({ idProducto: 3, nombre: 'Agotado', precio: 10, stock: 0, stockMinimo: 3, _tipo: 'accesorio' });
    assert.match(agotado, /AGOTADO/);
    assert.doesNotMatch(agotado, /Stock Bajo/);
});

function crearEntornoCargarProductos({ token = null } = {}) {
    const sesionStorage = crearStorage();
    if (token) sesionStorage.setItem('sintaxis_token', token);
    const llamadas = [];
    const gridCelulares = { innerHTML: '' };
    const containerAccesoriosSubcats = { innerHTML: '' };
    const contexto = {
        sessionStorage: sesionStorage,
        document: {
            getElementById: id => (id === 'gridCelulares' ? gridCelulares : (id === 'containerAccesoriosSubcats' ? containerAccesoriosSubcats : null))
        },
        celularesGlobal: [],
        accesoriosGlobal: [],
        ordenarAccesorios: lista => lista,
        filtrarProductos: () => {},
        actualizarMetricas: () => {},
        actualizarContadorStockCritico: () => {},
        fetch: async (url, opciones) => {
            llamadas.push({ url, opciones });
            const body = url === '/api/celulares'
                ? [{ idProducto: 1, nombre: 'Celular', precio: 100, stock: 4, stockMinimo: 2, activo: true, _tipo: 'celular' }]
                : [{ idProducto: 2, nombre: 'Accesorio', precio: 10, stock: 1, stockMinimo: 2, activo: true, _tipo: 'accesorio' }];
            return { ok: true, status: 200, json: async () => body };
        },
        console: { error: () => {} }
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('async function cargarProductos', 'function cambiarTab'), contexto);
    return { contexto, llamadas };
}

test('cargarProductos envía Authorization desde sessionStorage cuando hay sesión', async () => {
    const { contexto, llamadas } = crearEntornoCargarProductos({ token: 'jwt-staff' });

    await contexto.cargarProductos();

    assert.equal(llamadas.length, 2);
    for (const { url, opciones } of llamadas) {
        assert.ok(['/api/celulares', '/api/accesorios'].includes(url));
        assert.equal(opciones.cache, 'no-store');
        assert.equal(opciones.headers.Authorization, 'Bearer jwt-staff');
    }
    assert.equal(contexto.accesoriosGlobal[0].stockMinimo, 2);
});

test('cargarProductos omite Authorization cuando no hay sesión (proyección pública)', async () => {
    const { contexto, llamadas } = crearEntornoCargarProductos({ token: null });

    await contexto.cargarProductos();

    assert.equal(llamadas.length, 2);
    for (const { opciones } of llamadas) {
        assert.equal(opciones.headers, undefined);
    }
});

function crearEntornoLogin() {
    const sesionStorage = crearStorage();
    const elementos = {
        loginEmail: { value: 'staff@test.com' },
        loginPassword: { value: 'Secreta123!' },
        loginErrorMsg: { style: {}, textContent: '' }
    };
    let cargarProductosLlamadas = 0;
    let tokenAlCargar = null;
    let rolRespuesta = 'ADMIN';
    const contexto = {
        sessionStorage: sesionStorage,
        document: { getElementById: id => elementos[id] || { style: {}, textContent: '', value: '' } },
        fetch: async url => {
            if (url === '/api/auth/login') {
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        token: 'jwt-staff',
                        rol: rolRespuesta,
                        email: 'staff@test.com'
                    })
                };
            }
            return { ok: true, status: 200, json: async () => ({}) };
        },
        iniciarTemporizadorInactividad: () => {},
        activarCarritoDeUsuarioActual: () => {},
        toggleLoginModal: () => {},
        actualizarUIAuth: () => {},
        mostrarToast: () => {},
        sincronizarEstadoVipCliente: () => {},
        reanudarAccionPendiente: () => {},
        cargarProductos: async () => {
            cargarProductosLlamadas++;
            tokenAlCargar = sesionStorage.getItem('sintaxis_token');
        },
        console: { error: () => {} }
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('async function ejecutarLogin', 'async function cerrarSesion'), contexto);
    return {
        contexto,
        sesionStorage,
        setRol: rol => { rolRespuesta = rol; },
        estado: () => ({ cargarProductosLlamadas, tokenAlCargar })
    };
}

test('ejecutarLogin refresca el catálogo tras login de ADMIN/EMPLEADO con el token ya guardado', async () => {
    for (const rol of ['ADMIN', 'ROLE_EMPLEADO']) {
        const env = crearEntornoLogin();
        env.setRol(rol);

        await env.contexto.ejecutarLogin({ preventDefault: () => {} });

        assert.equal(env.sesionStorage.getItem('sintaxis_token'), 'jwt-staff');
        assert.equal(env.estado().cargarProductosLlamadas, 1);
        assert.equal(env.estado().tokenAlCargar, 'jwt-staff');
    }
});

test('ejecutarLogin de CLIENTE no fuerza recarga del catálogo', async () => {
    const env = crearEntornoLogin();
    env.setRol('ROLE_CLIENTE');

    await env.contexto.ejecutarLogin({ preventDefault: () => {} });

    assert.equal(env.estado().cargarProductosLlamadas, 0);
});

test('toggleAdminModal refresca el catálogo con el token del staff al abrir el panel', async () => {
    const sesionStorage = crearStorage();
    sesionStorage.setItem('sintaxis_token', 'jwt-staff');
    sesionStorage.setItem('sintaxis_rol', 'ROLE_ADMIN');
    const orden = [];
    const modal = { style: { display: 'none' } };
    const contexto = {
        sessionStorage: sesionStorage,
        document: { getElementById: id => (id === 'adminModal' ? modal : null) },
        verificarAccesoAdminServidor: async () => ({ autorizado: true, rol: 'ADMIN', status: 200 }),
        cargarProductos: async () => { orden.push('cargarProductos:' + sesionStorage.getItem('sintaxis_token')); },
        actualizarContadorStockCritico: () => { orden.push('contador'); },
        cambiarAdminTab: tab => { orden.push('tab:' + tab); },
        mostrarToast: () => {}
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('async function toggleAdminModal', 'function cambiarAdminTab'), contexto);

    await contexto.toggleAdminModal(true);

    assert.equal(modal.style.display, 'flex');
    assert.deepEqual(orden, ['cargarProductos:jwt-staff', 'contador', 'tab:todos']);
});

test('cerrarSesion refresca el catálogo sin Authorization después de limpiar la sesión', async () => {
    const sesionStorage = crearStorage();
    sesionStorage.setItem('sintaxis_token', 'jwt-staff');
    sesionStorage.setItem('sintaxis_rol', 'ROLE_ADMIN');
    const llamadas = [];
    let tokenAlCargar = 'sin-llamada';
    let alertas = 0;
    const contexto = {
        sessionStorage: sesionStorage,
        fetch: async (url, opciones) => {
            llamadas.push({ url, opciones });
            return { ok: true, status: 204 };
        },
        vaciarCarrito: () => {},
        limpiarAuthLocalStorage: () => {
            sesionStorage.removeItem('sintaxis_token');
            sesionStorage.removeItem('sintaxis_rol');
        },
        cancelarAccionPendiente: () => {},
        window: { ventasClienteCache: {} },
        detenerTemporizadorInactividad: () => {},
        actualizarUIAuth: () => {},
        cargarProductos: async () => { tokenAlCargar = sesionStorage.getItem('sintaxis_token'); },
        alert: () => { alertas++; },
        console: { error: () => {} }
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('async function cerrarSesion', 'function irPanelAdmin'), contexto);

    await contexto.cerrarSesion();

    assert.equal(llamadas[0].url, '/api/auth/logout');
    assert.equal(llamadas[0].opciones.headers.Authorization, 'Bearer jwt-staff');
    assert.equal(tokenAlCargar, null);
    assert.equal(alertas, 1);
});
