const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'app.js');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');

const INICIO = 'const MENSAJES_ERROR_GENERICOS_BACKEND';
const FIN = 'async function eliminarUsuarioAdmin';

function extraerGuardarUsuarioAdmin() {
    const desde = FUENTE.indexOf(INICIO);
    const hasta = FUENTE.indexOf(FIN);
    assert.ok(desde >= 0, 'No se encontró mensajeErrorUsuarioAdmin en app.js');
    assert.ok(hasta > desde, 'No se encontró el límite de guardarUsuarioAdmin en app.js');
    return FUENTE.slice(desde, hasta);
}

function crearEntorno({ status = 201, ok = true } = {}) {
    const estado = {
        alertas: [],
        modales: [],
        recargas: 0,
        jsonParseado: 0
    };

    const valores = {
        adminUserNombre: 'Ana',
        adminUserApellido: 'Gómez',
        adminUserEmail: 'ana@example.com',
        adminUserTelefono: '+54 9 11 1234-5678',
        adminUserDireccion: 'Av. Corrientes 1234',
        adminUserPassword: 'secreto123',
        adminUserRol: 'EMPLEADO'
    };

    const elementos = Object.fromEntries(
        Object.entries(valores).map(([id, value]) => [id, { value }])
    );
    elementos.userFormErrorMsg = { textContent: '', style: { display: 'none' } };

    const contexto = {
        localStorage: {
            getItem: () => null
        },
        sessionStorage: {
            getItem: clave => clave === 'sintaxis_token' ? 'jwt-admin' : null
        },
        document: {
            getElementById: id => {
                assert.ok(elementos[id], `Elemento no simulado: ${id}`);
                return elementos[id];
            }
        },
        usuarioEnEdicionId: null,
        alert: mensaje => estado.alertas.push(mensaje),
        console: { error: () => {} },
        toggleUserFormModal: abrir => estado.modales.push(abrir),
        cargarUsuariosAdmin: () => { estado.recargas++; },
        fetch: async () => ({
            ok,
            status,
            json: async () => {
                estado.jsonParseado++;
                throw new Error('No se debe parsear el cuerpo cuando res.ok es false');
            }
        })
    };

    vm.createContext(contexto);
    vm.runInContext(extraerGuardarUsuarioAdmin(), contexto);

    return {
        estado,
        errorMsg: elementos.userFormErrorMsg,
        ejecutar: () => contexto.guardarUsuarioAdmin({ preventDefault: () => {} })
    };
}

test('guardarUsuarioAdmin muestra un mensaje claro ante 409 sin romper el flujo', async () => {
    const env = crearEntorno({ ok: false, status: 409 });

    await env.ejecutar();

    assert.equal(
        env.errorMsg.textContent,
        'Error: El correo electrónico ya está registrado. Por favor, usa otro.'
    );
    assert.equal(env.errorMsg.style.display, 'block');
    assert.equal(env.estado.jsonParseado, 0);
    assert.deepEqual(env.estado.alertas, []);
    assert.deepEqual(env.estado.modales, []);
});

test('guardarUsuarioAdmin muestra mensajes genéricos para 400 y 500', async () => {
    const badRequest = crearEntorno({ ok: false, status: 400 });
    await badRequest.ejecutar();
    assert.equal(
        badRequest.errorMsg.textContent,
        'Error: Los datos ingresados no son válidos. Revisa el formulario.'
    );

    const serverError = crearEntorno({ ok: false, status: 500 });
    await serverError.ejecutar();
    assert.equal(
        serverError.errorMsg.textContent,
        'Error del servidor. Intenta nuevamente más tarde.'
    );
});

test('guardarUsuarioAdmin conserva el alta exitosa sin mostrar errores', async () => {
    const env = crearEntorno({ ok: true, status: 201 });

    await env.ejecutar();

    assert.equal(env.errorMsg.style.display, 'none');
    assert.equal(env.estado.alertas.length, 1);
    assert.match(env.estado.alertas[0], /creado con éxito/);
    assert.deepEqual(env.estado.modales, [false]);
    assert.equal(env.estado.recargas, 1);
});
