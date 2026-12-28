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

function crearEntornoRegistro({ password, confirmPassword, fetchImpl }) {
    const elementos = {
        registerErrorMsg: { style: { display: 'none' }, textContent: '' },
        regNombre: { value: 'Juan' },
        regApellido: { value: 'Pérez' },
        regEmail: { value: 'juan@test.com' },
        regPassword: { value: password },
        regPasswordConfirm: { value: confirmPassword },
        regTelefono: { value: '1123456789' },
        regDireccion: { value: 'Av. Corrientes 1234' }
    };
    const submitBtn = { disabled: false, textContent: 'Registrarse como Cliente' };
    const storage = new Map();
    const llamadas = [];
    const contexto = {
        document: {
            getElementById: id => elementos[id] || null
        },
        sessionStorage: {
            getItem: clave => storage.has(clave) ? storage.get(clave) : null,
            setItem: (clave, valor) => storage.set(clave, String(valor)),
            removeItem: clave => storage.delete(clave)
        },
        fetch: async (url, opciones) => {
            llamadas.push({ url, opciones });
            return fetchImpl(url, opciones);
        },
        console: { error: () => {} },
        alert: () => {},
        iniciarTemporizadorInactividad: () => {},
        activarCarritoDeUsuarioActual: () => {},
        toggleRegisterModal: () => {},
        actualizarUIAuth: () => {},
        sincronizarEstadoVipCliente: () => {},
        reanudarAccionPendiente: () => {}
    };
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('async function ejecutarRegistroPublico', 'let usuariosGlobal'), contexto);

    const event = {
        preventDefault: () => {},
        target: { querySelector: selector => selector === 'button[type="submit"]' ? submitBtn : null }
    };
    return { contexto, elementos, submitBtn, storage, llamadas, event };
}

test('registro público bloquea envío si las contraseñas no coinciden y conserva los campos', async () => {
    const env = crearEntornoRegistro({
        password: 'secreto1',
        confirmPassword: 'secreto2',
        fetchImpl: async () => {
            throw new Error('No debe llamarse a la API con contraseñas distintas');
        }
    });

    await env.contexto.ejecutarRegistroPublico(env.event);

    assert.equal(env.llamadas.length, 0);
    assert.equal(env.elementos.registerErrorMsg.textContent, 'Las contraseñas no coinciden');
    assert.equal(env.elementos.registerErrorMsg.style.display, 'block');
    assert.equal(env.elementos.regPassword.value, 'secreto1');
    assert.equal(env.elementos.regPasswordConfirm.value, 'secreto2');
    assert.equal(env.submitBtn.disabled, false);
});

test('registro público permite enviar cuando las contraseñas coinciden y limpia el error previo', async () => {
    const env = crearEntornoRegistro({
        password: 'secreto1',
        confirmPassword: 'secreto1',
        fetchImpl: async () => ({
            ok: true,
            status: 201,
            json: async () => ({
                token: 'jwt-nuevo',
                rol: 'ROLE_CLIENTE',
                email: 'juan@test.com',
                idCliente: 99
            })
        })
    });
    env.elementos.registerErrorMsg.textContent = 'Las contraseñas no coinciden';
    env.elementos.registerErrorMsg.style.display = 'block';

    await env.contexto.ejecutarRegistroPublico(env.event);

    assert.equal(env.llamadas.length, 1);
    assert.equal(env.llamadas[0].url, '/api/auth/register');
    assert.equal(env.llamadas[0].opciones.method, 'POST');
    const body = JSON.parse(env.llamadas[0].opciones.body);
    assert.equal(body.password, 'secreto1');
    assert.equal(Object.prototype.hasOwnProperty.call(body, 'regPasswordConfirm'), false);
    assert.equal(env.elementos.registerErrorMsg.textContent, '');
    assert.equal(env.elementos.registerErrorMsg.style.display, 'none');
    assert.equal(env.submitBtn.disabled, false);
    assert.equal(env.storage.get('sintaxis_token'), 'jwt-nuevo');
    assert.equal(env.storage.get('sintaxis_rol'), 'ROLE_CLIENTE');
});
