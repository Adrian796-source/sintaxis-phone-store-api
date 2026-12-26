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

test('poblarSelectSubcategoriasForm construye opciones con DOM seguro sin innerHTML', () => {
    const bloque = extraerFuncion('function normalizarTipoSubcategoria', 'function renderizarFiltrosSubcategorias');
    assert.doesNotMatch(bloque, /innerHTML/);

    function crearSelect() {
        return {
            opciones: [],
            replaceChildren() { this.opciones = []; },
            appendChild(nodo) { this.opciones.push(nodo); }
        };
    }

    const selects = {
        formSubcategoriaAccesorio: crearSelect(),
        formSubcategoriaCelular: crearSelect()
    };

    const contexto = {
        subcategoriasGlobal: [
            { idSubcategoria: 3, nombre: 'Fundas <img src=x onerror=alert(1)>', tipo: 'ACCESORIO' },
            { id: 5, nombre: 'Gama alta', tipo: 'celular' },
            { idSubcategoria: 9, nombre: 'Otro accesorio', tipo: 'ACCESORIO' }
        ],
        document: {
            getElementById: id => selects[id] || null,
            createElement: () => ({ tagName: 'OPTION', value: '', textContent: '' })
        }
    };
    vm.createContext(contexto);
    vm.runInContext(bloque, contexto);

    contexto.poblarSelectSubcategoriasForm();

    const accesorio = selects.formSubcategoriaAccesorio.opciones;
    assert.deepEqual(accesorio.map(o => ({ value: o.value, text: o.textContent })), [
        { value: '', text: '(Sin subcategoría de accesorio)' },
        { value: '3', text: 'Fundas <img src=x onerror=alert(1)>' },
        { value: '9', text: 'Otro accesorio' }
    ]);

    const celular = selects.formSubcategoriaCelular.opciones;
    assert.deepEqual(celular.map(o => ({ value: o.value, text: o.textContent })), [
        { value: '', text: '(Sin subcategoría de celular)' },
        { value: '5', text: 'Gama alta' }
    ]);
});

test('generarClaveIdempotencia usa Web Crypto y no Math.random', () => {
    const bloque = extraerFuncion('function generarClaveIdempotencia', 'function resetearClaveIdempotencia');
    assert.doesNotMatch(bloque, /Math\.random/);

    const contexto = {
        Date,
        Uint8Array,
        crypto: {
            getRandomValues: bytes => {
                for (let i = 0; i < bytes.length; i++) bytes[i] = i;
                return bytes;
            }
        }
    };
    vm.createContext(contexto);
    vm.runInContext(bloque, contexto);

    const clave = contexto.generarClaveIdempotencia();
    assert.match(clave, /^idem-[a-z0-9]+-000102030405060708090a0b0c0d0e0f$/);
});
