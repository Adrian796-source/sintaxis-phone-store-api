const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const STATIC = path.join(__dirname, '..', '..', 'main', 'resources', 'static');

const HTML_FILES = ['index.html', 'simulated-checkout.html', 'inactivity_modal_snippet.html'];
const JS_FILES = ['app.js', 'modal_pago.js', 'simulated-checkout.js', 'inactivity_js_snippet.js'];

function leer(archivo) {
    return fs.readFileSync(path.join(STATIC, archivo), 'utf8');
}

test('los HTML estáticos no contienen manejadores inline ni URLs javascript:', () => {
    for (const archivo of HTML_FILES) {
        const html = leer(archivo);
        assert.doesNotMatch(html, /\son[a-z]+\s*=/i, `${archivo} contiene manejadores inline`);
        assert.doesNotMatch(html, /javascript:/i, `${archivo} contiene URLs javascript:`);
    }
});

test('los HTML estáticos solo cargan scripts externos con src', () => {
    for (const archivo of HTML_FILES) {
        const html = leer(archivo);
        const etiquetasScript = html.match(/<script\b[^>]*>/gi) || [];
        for (const etiqueta of etiquetasScript) {
            assert.match(etiqueta, /\bsrc\s*=\s*["'][^"']+["']/i, `${archivo} contiene un script inline: ${etiqueta}`);
        }
    }
});

test('los JS estáticos no generan manejadores inline ni URLs javascript:', () => {
    for (const archivo of JS_FILES) {
        const js = leer(archivo);
        assert.doesNotMatch(js, /\son[a-z]+\s*=/i, `${archivo} genera manejadores inline`);
        assert.doesNotMatch(js, /javascript:/i, `${archivo} genera URLs javascript:`);
    }
});

function etiquetaInput(html, id) {
    const coincidencia = html.match(new RegExp(`<input\\b[^>]*\\bid=["']${id}["'][^>]*>`, 'i'));
    assert.ok(coincidencia, `No se encontró el input ${id}`);
    return coincidencia[0];
}

test('los campos de identificación y perfil tienen atributos autocomplete semánticos', () => {
    const html = leer('index.html');
    const esperados = {
        forgotEmail: 'email',
        resetEmail: 'email',
        resetTokenInput: 'one-time-code',
        loginEmail: 'username',
        loginPassword: 'current-password',
        regNombre: 'given-name',
        regApellido: 'family-name',
        regEmail: 'email',
        regPassword: 'new-password',
        regPasswordConfirm: 'new-password',
        regTelefono: 'tel',
        regDireccion: 'address-line1',
        adminUserNombre: 'given-name',
        adminUserApellido: 'family-name',
        adminUserEmail: 'email',
        adminUserTelefono: 'tel',
        adminUserDireccion: 'address-line1',
        adminUserPassword: 'new-password',
        formClienteNombre: 'given-name',
        formClienteApellido: 'family-name',
        formClienteTelefono: 'tel',
        formClienteDireccion: 'address-line1'
    };

    for (const [id, valor] of Object.entries(esperados)) {
        const etiqueta = etiquetaInput(html, id);
        assert.match(etiqueta, new RegExp(`autocomplete=["']${valor}["']`), `${id} debe tener autocomplete="${valor}"`);
    }
});

test('todos los campos de contraseña declaran autocomplete', () => {
    const html = leer('index.html');
    const passwordInputs = html.match(/<input\b[^>]*\btype=["']password["'][^>]*>/gi) || [];
    assert.ok(passwordInputs.length > 0, 'Debe haber campos de contraseña en el HTML');
    for (const etiqueta of passwordInputs) {
        assert.match(etiqueta, /\bautocomplete=["'](?:current-password|new-password)["']/i, `Campo password sin autocomplete: ${etiqueta}`);
    }
});

test('las URLs de imagen interpoladas en atributos src se escapan', () => {
    const js = leer('app.js');
    const interpolaciones = js.match(/src="\$\{[^}]+\}"/g) || [];
    assert.ok(interpolaciones.length > 0, 'Debe haber imágenes renderizadas dinámicamente');
    for (const fragmento of interpolaciones) {
        assert.match(fragmento, /^src="\$\{escapeHtml\(/, `URL de imagen sin escapar: ${fragmento}`);
    }
});
