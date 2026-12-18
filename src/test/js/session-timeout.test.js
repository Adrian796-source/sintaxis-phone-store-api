const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

const MARCADOR_INICIO_INACTIVIDAD = '// ==================== GESTIÓN DE INACTIVIDAD';
const MARCADOR_FIN_INACTIVIDAD = '// ==================== FIN GESTIÓN DE INACTIVIDAD';
const MARCADOR_INICIO_401 = '// ==================== MANEJO GLOBAL DE TOKEN EXPIRADO (401)';
const MARCADOR_FIN_401 = '// ==================== FIN MANEJO GLOBAL 401';

function extraerBloque(inicio, fin) {
    const desde = FUENTE.indexOf(inicio);
    const hasta = FUENTE.indexOf(fin);
    assert.ok(desde >= 0 && hasta > desde, `No se encontraron los marcadores: ${inicio}`);
    return FUENTE.slice(desde, hasta);
}

function crearEntorno() {
    const estado = {
        ahora: 0,
        siguienteId: 1,
        timers: new Map(),
        windowListeners: new Map(),
        documentListeners: new Map(),
        storage: new Map(),
        sessionStorageMap: new Map(),
        toasts: [],
        proximaRespuesta: 200,
        llamadas: {
            vaciarCarrito: 0,
            cancelarAccionPendiente: 0,
            actualizarUIAuth: 0,
            limpiarSesionLocal: 0,
            fetch: []
        }
    };

    const modal = { style: { display: 'none' } };
    const countdown = { textContent: '' };
    const adminModal = { style: { display: 'flex' } };
    const perfilModal = { style: { display: 'flex' } };
    const elementos = {
        inactivityModal: modal,
        inactivityCountdown: countdown,
        adminModal,
        miPerfilModal: perfilModal
    };

    const localStorage = {
        getItem: clave => estado.storage.has(clave) ? estado.storage.get(clave) : null,
        setItem: (clave, valor) => estado.storage.set(clave, String(valor)),
        removeItem: clave => estado.storage.delete(clave)
    };
    const sessionStorage = {
        getItem: clave => estado.sessionStorageMap.has(clave) ? estado.sessionStorageMap.get(clave) : null,
        setItem: (clave, valor) => estado.sessionStorageMap.set(clave, String(valor)),
        removeItem: clave => estado.sessionStorageMap.delete(clave)
    };

    function agregar(mapa, evento, fn) {
        if (!mapa.has(evento)) mapa.set(evento, new Set());
        mapa.get(evento).add(fn);
    }

    function quitar(mapa, evento, fn) {
        if (mapa.has(evento)) mapa.get(evento).delete(fn);
    }

    const windowObj = {
        addEventListener: (evento, fn) => agregar(estado.windowListeners, evento, fn),
        removeEventListener: (evento, fn) => quitar(estado.windowListeners, evento, fn),
        fetch: async (url, opciones) => {
            estado.llamadas.fetch.push({ url, opciones });
            return { status: estado.proximaRespuesta };
        }
    };

    const documentObj = {
        hidden: false,
        addEventListener: (evento, fn) => agregar(estado.documentListeners, evento, fn),
        removeEventListener: (evento, fn) => quitar(estado.documentListeners, evento, fn),
        getElementById: id => elementos[id] || null
    };

    const contexto = {
        window: windowObj,
        document: documentObj,
        localStorage,
        sessionStorage,
        Date: { now: () => estado.ahora },
        setTimeout: (fn, ms) => {
            const id = estado.siguienteId++;
            estado.timers.set(id, { fn, time: estado.ahora + ms, interval: null });
            return id;
        },
        clearTimeout: id => estado.timers.delete(id),
        setInterval: (fn, ms) => {
            const id = estado.siguienteId++;
            estado.timers.set(id, { fn, time: estado.ahora + ms, interval: ms });
            return id;
        },
        clearInterval: id => estado.timers.delete(id),
        mostrarToast: (mensaje, tipo) => estado.toasts.push({ mensaje, tipo }),
        vaciarCarrito: () => { estado.llamadas.vaciarCarrito++; },
        cancelarAccionPendiente: () => { estado.llamadas.cancelarAccionPendiente++; },
        actualizarUIAuth: () => { estado.llamadas.actualizarUIAuth++; },
        limpiarSesionLocal: () => {
            estado.llamadas.limpiarSesionLocal++;
            estado.sessionStorageMap.delete('sintaxis_token');
            estado.sessionStorageMap.delete('sintaxis_rol');
            estado.sessionStorageMap.delete('sintaxis_email');
            estado.sessionStorageMap.delete('sintaxis_idCliente');
        },
        limpiarAuthLocalStorage: () => {
            ['sintaxis_token', 'sintaxis_rol', 'sintaxis_role', 'sintaxis_email',
                'sintaxis_user', 'sintaxis_idCliente', 'sintaxis_esVip',
                'sintaxis_puntos', 'sintaxis_puntosParaVip', 'sintaxis_sesion_expira']
                .forEach(k => estado.sessionStorageMap.delete(k));
        },
        fetch: (...args) => windowObj.fetch(...args),
        console: { error: () => {} }
    };

    vm.createContext(contexto);
    vm.runInContext(extraerBloque(MARCADOR_INICIO_INACTIVIDAD, MARCADOR_FIN_INACTIVIDAD), contexto);
    vm.runInContext(extraerBloque(MARCADOR_INICIO_401, MARCADOR_FIN_401), contexto);

    function avanzar(ms) {
        const objetivo = estado.ahora + ms;
        while (true) {
            let proximoId = null;
            let proximo = null;
            for (const [id, timer] of estado.timers) {
                if (timer.time <= objetivo && (proximo === null || timer.time < proximo.time)) {
                    proximoId = id;
                    proximo = timer;
                }
            }
            if (proximo === null) break;

            estado.ahora = proximo.time;
            if (proximo.interval) {
                proximo.time += proximo.interval;
            } else {
                estado.timers.delete(proximoId);
            }
            proximo.fn();
        }
        estado.ahora = objetivo;
    }

    function saltarTiempo(ms) {
        // Simula suspensión del navegador: avanza el reloj sin ejecutar timers.
        estado.ahora += ms;
    }

    return {
        estado,
        modal,
        countdown,
        adminModal,
        perfilModal,
        avanzar,
        saltarTiempo,
        ejecutar: codigo => vm.runInContext(codigo, contexto),
        obtener: nombre => vm.runInContext(nombre, contexto)
    };
}

test('la inactividad total es de 5 minutos y registra todos los eventos', () => {
    const env = crearEntorno();

    assert.equal(env.obtener('IDLE_TIME_MS'), 270000);
    assert.equal(env.obtener('COUNTDOWN_TIME_S'), 30);
    assert.equal(env.obtener('TOTAL_IDLE_TIME_MS'), 300000);

    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.ejecutar('iniciarTemporizadorInactividad()');

    for (const evento of ['mousemove', 'keydown', 'click', 'scroll', 'touchstart', 'input']) {
        assert.equal(env.estado.windowListeners.get(evento)?.size, 1, `Falta el listener ${evento}`);
    }
    assert.equal(env.estado.windowListeners.get('focus')?.size, 1);
    assert.equal(env.estado.documentListeners.get('visibilitychange')?.size, 1);
});

test('la actividad reinicia el temporizador y evita el logout prematuro', () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.ejecutar('iniciarTemporizadorInactividad()');

    env.avanzar(200000);
    env.ejecutar('registrarActividadUsuario()');
    env.avanzar(200000);

    assert.equal(env.modal.style.display, 'none');
    assert.equal(env.estado.sessionStorageMap.has('sintaxis_token'), true);

    env.avanzar(70000);
    assert.equal(env.modal.style.display, 'flex');
    assert.equal(env.countdown.textContent, 30);
});

test('cierra la sesión a los 5 minutos, limpia estado y revoca el token', () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token-abc');
    env.estado.sessionStorageMap.set('sintaxis_rol', 'ROLE_CLIENTE');
    env.estado.sessionStorageMap.set('sintaxis_email', 'cliente@test.com');
    env.estado.sessionStorageMap.set('sintaxis_idCliente', '7');
    env.estado.storage.set('sintaxis_carrito', '[]');
    env.estado.storage.set('carrito_7', '[]');

    env.ejecutar('iniciarTemporizadorInactividad()');
    env.avanzar(270000);

    assert.equal(env.modal.style.display, 'flex');
    assert.equal(env.countdown.textContent, 30);

    env.avanzar(30000);

    assert.equal(env.estado.sessionStorageMap.has('sintaxis_token'), false);
    assert.equal(env.estado.sessionStorageMap.has('sintaxis_rol'), false);
    assert.equal(env.estado.sessionStorageMap.has('sintaxis_email'), false);
    assert.equal(env.estado.sessionStorageMap.has('sintaxis_idCliente'), false);
    assert.equal(env.estado.llamadas.vaciarCarrito, 1);
    assert.equal(env.estado.llamadas.cancelarAccionPendiente, 1);
    assert.equal(env.estado.llamadas.actualizarUIAuth, 1);
    assert.ok(env.estado.toasts.some(t => t.mensaje.includes('5 minutos de inactividad') && t.tipo === 'error'));
    assert.equal(env.modal.style.display, 'none');
    assert.equal(env.adminModal.style.display, 'none');
    assert.equal(env.perfilModal.style.display, 'none');

    assert.equal(env.estado.llamadas.fetch.length, 1);
    assert.equal(env.estado.llamadas.fetch[0].url, '/api/auth/logout');
    assert.equal(env.estado.llamadas.fetch[0].opciones.method, 'POST');
    assert.equal(env.estado.llamadas.fetch[0].opciones.headers.Authorization, 'Bearer token-abc');
    assert.equal(env.estado.llamadas.fetch[0].opciones.keepalive, true);
});

test('si el navegador estuvo suspendido más de 5 minutos, la primera actividad cierra la sesión', () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.ejecutar('iniciarTemporizadorInactividad()');

    env.saltarTiempo(300001);
    env.ejecutar('registrarActividadUsuario()');

    assert.equal(env.estado.sessionStorageMap.has('sintaxis_token'), false);
    assert.equal(env.estado.llamadas.vaciarCarrito, 1);
    assert.ok(env.estado.toasts.some(t => t.mensaje.includes('5 minutos de inactividad')));
});

test('el botón Continuar Trabajando reinicia el ciclo de 5 minutos', () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.ejecutar('iniciarTemporizadorInactividad()');

    env.avanzar(270000);
    assert.equal(env.modal.style.display, 'flex');

    env.ejecutar('resetInactivityTimer()');
    assert.equal(env.modal.style.display, 'none');
    assert.ok(env.estado.toasts.some(t => t.mensaje.includes('Sesión extendida')));

    env.avanzar(270000);
    assert.equal(env.modal.style.display, 'flex');
    assert.equal(env.countdown.textContent, 30);
});

test('detener el temporizador elimina listeners y no deja timers activos', () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.ejecutar('iniciarTemporizadorInactividad()');
    env.ejecutar('detenerTemporizadorInactividad()');

    for (const evento of ['mousemove', 'keydown', 'click', 'scroll', 'touchstart', 'input']) {
        assert.equal(env.estado.windowListeners.get(evento)?.size || 0, 0, `Listener ${evento} no removido`);
    }
    assert.equal(env.estado.windowListeners.get('focus')?.size || 0, 0);
    assert.equal(env.estado.documentListeners.get('visibilitychange')?.size || 0, 0);

    env.avanzar(400000);
    assert.equal(env.estado.llamadas.vaciarCarrito, 0);
});

test('el interceptor 401 limpia la sesión y notifica en endpoints protegidos', async () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.estado.proximaRespuesta = 401;

    await env.ejecutar('window.fetch("/api/ventas")');

    assert.equal(env.estado.sessionStorageMap.has('sintaxis_token'), false);
    assert.equal(env.estado.llamadas.limpiarSesionLocal, 1);
    assert.ok(env.estado.toasts.some(t => t.mensaje.includes('Tu sesión expiró')));
});

test('el interceptor 401 no interfiere con los endpoints de autenticación', async () => {
    const env = crearEntorno();
    env.estado.sessionStorageMap.set('sintaxis_token', 'token');
    env.estado.proximaRespuesta = 401;

    await env.ejecutar('window.fetch("/api/auth/login")');
    await env.ejecutar('window.fetch("/api/auth/logout")');

    assert.equal(env.estado.sessionStorageMap.has('sintaxis_token'), true);
    assert.equal(env.estado.llamadas.limpiarSesionLocal, 0);
});
