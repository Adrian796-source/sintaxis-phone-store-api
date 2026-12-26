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

test('renderizarFiltrosSubcategorias construye botones con DOM seguro y conserva filtros/estado activo', () => {
    const bloque = extraerFuncion('function renderizarFiltrosSubcategorias', '// --- Panel de Administración: Editar');
    assert.doesNotMatch(bloque, /innerHTML/);

    function crearNodo(tag) {
        return {
            tagName: String(tag).toUpperCase(),
            type: '',
            className: '',
            textContent: '',
            dataset: {},
            style: {},
            children: [],
            listeners: {},
            appendChild(nodo) { this.children.push(nodo); nodo.parentNode = this; },
            replaceChildren() { this.children = []; },
            addEventListener(tipo, fn) { this.listeners[tipo] = fn; }
        };
    }

    const container = crearNodo('div');
    const llamadas = [];
    const contexto = {
        categoriaActiva: 'celulares',
        subcategoriaActiva: 'Gama alta',
        subcategoriasGlobal: [
            { idSubcategoria: 3, nombre: 'Fundas <img src=x onerror=alert(1)>', tipo: 'ACCESORIO' },
            { id: 5, nombre: 'Gama alta', tipo: 'celular' },
            { id: 6, nombre: 'Gama media', tipo: 'CELULAR' }
        ],
        document: {
            getElementById: id => id === 'subcategoriaContainer' ? container : null,
            createElement: tag => crearNodo(tag)
        },
        normalizarTipoSubcategoria: tipo => {
            if (!tipo) return 'ACCESORIO';
            return String(tipo).trim().toUpperCase();
        },
        cambiarSubcategoria: nombre => llamadas.push(nombre)
    };
    vm.createContext(contexto);
    vm.runInContext(bloque, contexto);
    contexto.renderizarFiltrosSubcategorias();

    assert.equal(container.children.length, 4);
    const etiqueta = container.children[0];
    assert.equal(etiqueta.tagName, 'SPAN');
    assert.equal(etiqueta.textContent, 'Subcategorías Celulares:');
    assert.equal(etiqueta.style.fontSize, '0.75rem');

    const botones = container.children.slice(1);
    assert.deepEqual(botones.map(b => b.tagName), ['BUTTON', 'BUTTON', 'BUTTON']);
    assert.deepEqual(botones.map(b => b.textContent), ['Todas', 'Gama alta', 'Gama media']);
    assert.deepEqual(botones.map(b => b.dataset.subcategoria), ['Todas', 'Gama alta', 'Gama media']);
    assert.deepEqual(botones.map(b => b.className), [
        'btn subcat-btn',
        'btn subcat-btn active',
        'btn subcat-btn'
    ]);
    assert.equal(botones[1].style.background, 'var(--accent-cyan)');
    assert.equal(botones[1].style.color, '#090A0F');
    assert.equal(botones[0].style.background, 'transparent');
    assert.equal(botones[0].style.border, '1px solid var(--border-color)');

    assert.equal(typeof container.listeners.click, 'function');
    container.listeners.click({
        target: {
            closest: selector => selector === '.subcat-btn' ? botones[2] : null
        }
    });
    assert.deepEqual(llamadas, ['Gama media']);

    contexto.categoriaActiva = 'accesorios';
    contexto.subcategoriaActiva = 'Todas';
    contexto.renderizarFiltrosSubcategorias();

    const botonesAccesorio = container.children.slice(1).map(b => b.textContent);
    assert.deepEqual(botonesAccesorio, ['Todas', 'Fundas <img src=x onerror=alert(1)>']);
    assert.equal(container.children[0].textContent, 'Subcategorías Accesorios:');
    assert.equal(container.children[1].className, 'btn subcat-btn active');

    contexto.categoriaActiva = 'todos';
    contexto.renderizarFiltrosSubcategorias();
    assert.equal(container.children.length, 0);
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
