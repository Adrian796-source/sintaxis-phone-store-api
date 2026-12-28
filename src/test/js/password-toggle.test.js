const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const STATIC = path.join(__dirname, '..', '..', 'main', 'resources', 'static');
const APP_JS = path.join(STATIC, 'app.js');
const INDEX_HTML = path.join(STATIC, 'index.html');
const FUENTE = fs.readFileSync(APP_JS, 'utf8');
const HTML = fs.readFileSync(INDEX_HTML, 'utf8');

function extraerFuncion(inicio, fin) {
    const desde = FUENTE.indexOf(inicio);
    const hasta = FUENTE.indexOf(fin, desde + inicio.length);
    assert.ok(desde >= 0, `No se encontró ${inicio} en app.js`);
    assert.ok(hasta > desde, `No se encontró el límite ${fin} para ${inicio}`);
    return FUENTE.slice(desde, hasta);
}

function crearEntornoHelper() {
    const contexto = {};
    vm.createContext(contexto);
    vm.runInContext(extraerFuncion('function alternarVisibilidadPassword', 'function ejecutarAccionClick'), contexto);
    return contexto;
}

function crearBoton() {
    const atributos = { 'aria-label': 'Mostrar contraseña', 'aria-pressed': 'false' };
    const icono = { textContent: '👁' };
    return {
        atributos,
        icono,
        setAttribute: (nombre, valor) => { atributos[nombre] = valor; },
        querySelector: selector => selector === '[aria-hidden="true"]' ? icono : null
    };
}

test('alternarVisibilidadPassword cambia type y estado ARIA del botón en ambos sentidos', () => {
    const contexto = crearEntornoHelper();
    const input = { type: 'password' };
    const boton = crearBoton();

    contexto.alternarVisibilidadPassword(input, boton);
    assert.equal(input.type, 'text');
    assert.equal(boton.atributos['aria-pressed'], 'true');
    assert.equal(boton.atributos['aria-label'], 'Ocultar contraseña');
    assert.equal(boton.icono.textContent, '🙈');

    contexto.alternarVisibilidadPassword(input, boton);
    assert.equal(input.type, 'password');
    assert.equal(boton.atributos['aria-pressed'], 'false');
    assert.equal(boton.atributos['aria-label'], 'Mostrar contraseña');
    assert.equal(boton.icono.textContent, '👁');
});

test('los toggles de contraseña funcionan de forma independiente por campo', () => {
    const contexto = crearEntornoHelper();
    const login = { type: 'password' };
    const registro = { type: 'password' };
    const confirmacion = { type: 'password' };
    const botonLogin = crearBoton();
    const botonRegistro = crearBoton();
    const botonConfirmacion = crearBoton();

    contexto.alternarVisibilidadPassword(login, botonLogin);
    contexto.alternarVisibilidadPassword(confirmacion, botonConfirmacion);

    assert.equal(login.type, 'text');
    assert.equal(registro.type, 'password');
    assert.equal(confirmacion.type, 'text');
    assert.equal(botonLogin.atributos['aria-pressed'], 'true');
    assert.equal(botonRegistro.atributos['aria-pressed'], 'false');
    assert.equal(botonConfirmacion.atributos['aria-pressed'], 'true');
});

test('index.html incluye toggle accesible para login, registro y repetir contraseña', () => {
    for (const id of ['loginPassword', 'regPassword', 'regPasswordConfirm']) {
        const campo = HTML.match(new RegExp(`<div class="password-field">[\\s\\S]*?id="${id}"[\\s\\S]*?</div>`, 'i'));
        assert.ok(campo, `No se encontró el contenedor de contraseña para ${id}`);
        assert.match(campo[0], new RegExp(`<input[^>]*type="password"[^>]*id="${id}"`, 'i'));
        assert.match(campo[0], new RegExp(`<button[^>]*type="button"[^>]*data-action="toggle-password"[^>]*data-password-target="${id}"`, 'i'));
        assert.match(campo[0], /aria-label="Mostrar contraseña"/i);
        assert.match(campo[0], /aria-pressed="false"/i);
    }

    const ids = [...HTML.matchAll(/\sid="([^"]+)"/g)].map(m => m[1]);
    assert.equal(new Set(ids).size, ids.length, 'index.html no debe contener IDs duplicados');
    for (const id of ['loginPassword', 'regPassword', 'regPasswordConfirm']) {
        assert.match(HTML, new RegExp(`<label[^>]*for="${id}"`, 'i'), `El label de ${id} debe estar asociado`);
    }
});
