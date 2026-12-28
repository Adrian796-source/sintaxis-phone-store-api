let celularesGlobal = window.celularesGlobal || [];
let accesoriosGlobal = window.accesoriosGlobal || [];
let categoriaActiva = window.categoriaActiva || 'todos';
let subcategoriaActiva = window.subcategoriaActiva || 'Todas';
window.ventasClienteCache = window.ventasClienteCache || {};
window.ventasAdminCache = window.ventasAdminCache || {};

/**
 * Devuelve el nombre de la subcategoría de un accesorio de forma segura.
 * Soporta respuestas con `subcategoriaNombre` (DTO) o `subcategoria` (objeto/string).
 */
function obtenerNombreSubcategoria(accesorio) {
    let sub = accesorio ? (accesorio.subcategoriaNombre ?? accesorio.subcategoria) : '';
    if (sub && typeof sub === 'object') {
        sub = sub.nombre;
    }
    return String(sub || '').trim();
}

/**
 * Orden compuesto de accesorios:
 * 1) nombre de subcategoría ASC (agrupados),
 * 2) id de accesorio DESC (los más nuevos primero dentro del grupo).
 * Los accesorios sin subcategoría quedan al final (NULLS LAST).
 */
function ordenarPorSubcategoriaYIdDesc(productos) {
    return [...(productos || [])].sort((a, b) => {
        const subA = obtenerNombreSubcategoria(a);
        const subB = obtenerNombreSubcategoria(b);

        if (subA !== subB) {
            if (!subA) return 1;
            if (!subB) return -1;
            return subA.localeCompare(subB, 'es', { sensitivity: 'base' });
        }

        const idA = Number(a.idProducto ?? a.id ?? 0);
        const idB = Number(b.idProducto ?? b.id ?? 0);
        return idB - idA;
    });
}

function ordenarAccesorios(accesorios) {
    return ordenarPorSubcategoriaYIdDesc(accesorios);
}

function ordenarCelulares(celulares) {
    return ordenarPorSubcategoriaYIdDesc(celulares);
}

// Función para mostrar/ocultar la Landing Page
function mostrarLandingPage(mostrar) {
    const landing = document.getElementById('landingPageView');
    if (!landing) return;
    if (mostrar) {
        landing.style.display = 'flex';
        landing.style.opacity = '1';
        landing.style.visibility = 'visible';
        landing.style.pointerEvents = 'auto';
        landing.style.transform = 'scale(1)';
    } else {
        landing.style.display = 'none';
        landing.style.opacity = '0';
        landing.style.visibility = 'hidden';
        landing.style.pointerEvents = 'none';
    }
}

// --- Navegación desde la portada pública ---
// Oculta la landing y reutiliza los flujos existentes (tablas, modales y auth).
function irAlCatalogoDesdeLanding(tab = 'todos') {
    mostrarLandingPage(false);
    cambiarTab(tab);
    const toolbar = document.querySelector('.toolbar');
    if (toolbar?.scrollIntoView) {
        requestAnimationFrame(() => toolbar.scrollIntoView({ behavior: 'smooth', block: 'start' }));
    }
}

function abrirRegistroDesdeLanding() {
    mostrarLandingPage(false);
    abrirModalRegistroPublico();
}

function abrirLoginDesdeLanding() {
    mostrarLandingPage(false);
    toggleLoginModal(true);
}

function abrirRecuperarPasswordDesdeLanding() {
    mostrarLandingPage(false);
    abrirModalForgotPassword();
}

async function cargarProductos() {
    const gridCelulares = document.getElementById('gridCelulares');
    const containerAccesoriosSubcats = document.getElementById('containerAccesoriosSubcats');
    
    const loadingHtml = `<div class="empty-state" style="grid-column: 1 / -1; padding: 2rem; text-align: center; color: var(--text-secondary);">Conectando con el núcleo API (/api/celulares y /api/accesorios)...</div>`;
    if (gridCelulares) gridCelulares.innerHTML = loadingHtml;
    if (containerAccesoriosSubcats) containerAccesoriosSubcats.innerHTML = loadingHtml;

    try {
        // El DTO de backoffice (con stockMinimo/activo) solo se entrega a
        // ADMIN/EMPLEADO autenticados; el público recibe la proyección sin
        // campos internos. Enviamos el JWT solo si existe en sessionStorage.
        const token = (sessionStorage.getItem('sintaxis_token') || '').trim();
        const opcionesCatalogo = { cache: 'no-store' };
        if (token) {
            opcionesCatalogo.headers = { 'Authorization': 'Bearer ' + token };
        }
        const [resCelulares, resAccesorios] = await Promise.all([
            fetch('/api/celulares', opcionesCatalogo),
            fetch('/api/accesorios', opcionesCatalogo)
        ]);

        let dataCelulares = [];
        let dataAccesorios = [];

        if (resCelulares.ok) {
            const jsonC = await resCelulares.json();
            dataCelulares = Array.isArray(jsonC) ? jsonC : (jsonC.content || []);
        }

        if (resAccesorios.ok) {
            const jsonA = await resAccesorios.json();
            dataAccesorios = Array.isArray(jsonA) ? jsonA : (jsonA.content || []);
        }

        celularesGlobal = dataCelulares.map(p => ({ ...p, _tipo: 'celular' }));
        accesoriosGlobal = ordenarAccesorios(dataAccesorios.map(p => ({ ...p, _tipo: 'accesorio' })));

        filtrarProductos();
        actualizarMetricas([...celularesGlobal, ...accesoriosGlobal]);
        actualizarContadorStockCritico();
    } catch (error) {
        console.error(error);
        const errorHtml = `<div class="empty-state" style="grid-column: 1 / -1; padding: 2rem; text-align: center; color: var(--danger-rose);">
            <strong>Error de conexión con el servidor</strong>
            <p>No se pudo obtener la información de <code>/api/celulares</code> y <code>/api/accesorios</code>. Verifique el estado de Spring Boot.</p>
        </div>`;
        if (gridCelulares) gridCelulares.innerHTML = errorHtml;
        if (containerAccesoriosSubcats) containerAccesoriosSubcats.innerHTML = errorHtml;
    }
}

function cambiarTab(tab) {
    categoriaActiva = tab;
    subcategoriaActiva = 'Todas';
    
    const subContainer = document.getElementById('subcategoriaContainer');
    if (tab === 'celulares' || tab === 'accesorios') {
        subContainer.style.display = 'flex';
        renderizarFiltrosSubcategorias();
        cambiarSubcategoria('Todas', false); // No dispara doble filtro innecesario
    } else {
        subContainer.style.display = 'none';
    }

    ['todos', 'celulares', 'accesorios'].forEach(t => {
        const btn = document.getElementById(`tab-${t}`);
        if (t === tab) {
            btn.style.background = 'var(--accent-cyan)';
            btn.style.color = '#090A0F';
            btn.style.fontWeight = '600';
        } else {
            btn.style.background = 'transparent';
            btn.style.color = 'var(--text-secondary)';
            btn.style.fontWeight = '400';
        }
    });
    filtrarProductos();
}

function cambiarSubcategoria(sub, ejecutarFiltro = true) {
    subcategoriaActiva = sub;
    const botones = document.querySelectorAll('.subcat-btn');
    botones.forEach(btn => {
        if (btn.textContent.trim() === sub) {
            btn.style.background = 'var(--accent-cyan)';
            btn.style.color = '#090A0F';
            btn.style.fontWeight = '600';
            btn.style.border = 'none';
        } else {
            btn.style.background = 'transparent';
            btn.style.color = 'var(--text-secondary)';
            btn.style.fontWeight = '400';
            btn.style.border = '1px solid var(--border-color)';
        }
    });
    if (ejecutarFiltro) {
        filtrarProductos();
    }
}

function filtrarPorSubcategoriaActiva(productos) {
    if (subcategoriaActiva === 'Todas') return productos;

    const buscada = subcategoriaActiva.trim().toLowerCase();
    return productos.filter(p => {
        const subNorm = obtenerNombreSubcategoria(p).toLowerCase();
        return subNorm === buscada || (subNorm?.includes(buscada));
    });
}

/**
 * Predicado compartido de stock crítico (badge, filtro de catálogo y panel).
 * Si el producto no expone stockMinimo (DTO público) devuelve false para no
 * marcar falsos positivos comparando contra 0/undefined.
 */
function esStockCritico(p) {
    if (p?.stockMinimo === undefined || p.stockMinimo === null || p.stockMinimo === '') return false;
    const stock = Number(p.stock ?? 0);
    const minimo = Number(p.stockMinimo);
    if (!Number.isFinite(stock) || !Number.isFinite(minimo)) return false;
    return stock <= minimo;
}

/**
 * Aplica búsqueda, estado, disponibilidad y ordenamiento al catálogo.
 * Es una función pura (no toca el DOM) para poder testearla de forma aislada.
 */
function aplicarFiltrosCatalogo(productos, opciones = {}) {
    const query = String(opciones.query || '').trim().toLowerCase();
    const estadoFiltro = opciones.estado || 'todos';
    const sortFiltro = opciones.orden || 'default';
    const soloDisponibles = opciones.soloDisponibles === true;

    const filtrados = (productos || []).filter(p => {
        const matchQuery = !query ||
            (p.nombre && String(p.nombre).toLowerCase().includes(query)) ||
            (p.marca && String(p.marca).toLowerCase().includes(query)) ||
            (p.descripcion && String(p.descripcion).toLowerCase().includes(query)) ||
            (p.modelo && String(p.modelo).toLowerCase().includes(query));

        let matchEstado = true;
        if (estadoFiltro === 'activos') {
            matchEstado = p.activo === true;
        } else if (estadoFiltro === 'stock-bajo') {
            matchEstado = esStockCritico(p);
        }

        const matchDisponibilidad = !soloDisponibles || Number(p.stock || 0) > 0;
        return matchQuery && matchEstado && matchDisponibilidad;
    });

    if (sortFiltro === 'precio-asc') {
        filtrados.sort((a, b) => (a.precio || 0) - (b.precio || 0));
    } else if (sortFiltro === 'precio-desc') {
        filtrados.sort((a, b) => (b.precio || 0) - (a.precio || 0));
    } else if (sortFiltro === 'nombre-az') {
        filtrados.sort((a, b) => String(a.nombre || '').localeCompare(String(b.nombre || ''), 'es', { sensitivity: 'base' }));
    } else if (sortFiltro === 'stock-desc') {
        filtrados.sort((a, b) => Number(b.stock || 0) - Number(a.stock || 0));
    }

    return filtrados;
}

function filtrarProductos() {
    let fuente = [];
    if (categoriaActiva === 'todos') {
        fuente = [...celularesGlobal, ...accesoriosGlobal];
    } else if (categoriaActiva === 'celulares') {
        fuente = filtrarPorSubcategoriaActiva(celularesGlobal);
    } else if (categoriaActiva === 'accesorios') {
        fuente = filtrarPorSubcategoriaActiva(accesoriosGlobal);
    }

    const filtrados = aplicarFiltrosCatalogo(fuente, {
        query: document.getElementById('searchInput').value,
        estado: document.getElementById('filterEstado').value,
        orden: document.getElementById('filterSort') ? document.getElementById('filterSort').value : 'default',
        soloDisponibles: Boolean(document.getElementById('filterInStock')?.checked)
    });

    renderizarProductos(filtrados);
}

function limpiarFiltrosCatalogo() {
    const search = document.getElementById('searchInput');
    const estado = document.getElementById('filterEstado');
    const sort = document.getElementById('filterSort');
    const inStock = document.getElementById('filterInStock');
    if (search) search.value = '';
    if (estado) estado.value = 'todos';
    if (sort) sort.value = 'default';
    if (inStock) inStock.checked = false;
    filtrarProductos();
}

function irAlCatalogoDesdePerfil() {
    toggleMisComprasModal(false);
    toggleMiPerfilModal(false);
    mostrarLandingPage(false);
    const toolbar = document.querySelector('.toolbar');
    if (toolbar?.scrollIntoView) {
        toolbar.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
}

function cerrarCarritoYVerCatalogo() {
    const drawer = document.getElementById('cartDrawer');
    if (drawer) drawer.classList.remove('open');
    mostrarLandingPage(false);
    const toolbar = document.querySelector('.toolbar');
    if (toolbar?.scrollIntoView) {
        toolbar.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
}

function renderizarProductos(productos) {
    const sectionCelulares = document.getElementById('sectionCelulares');
    const sectionAccesorios = document.getElementById('sectionAccesorios');
    const gridCelulares = document.getElementById('gridCelulares');
    const containerAccesoriosSubcats = document.getElementById('containerAccesoriosSubcats');
    
    const countCelularesEl = document.getElementById('countCelulares');
    const countAccesoriosEl = document.getElementById('countAccesorios');

    // Separar celulares y accesorios
    const celularesList = productos.filter(p => p._tipo === 'celular');
    const accesoriosList = productos.filter(p => p._tipo === 'accesorio');

    countCelularesEl.textContent = celularesList.length;
    countAccesoriosEl.textContent = accesoriosList.length;

    // Controlar visibilidad según pestaña activa (todos, celulares, accesorios)
    if (categoriaActiva === 'celulares') {
        sectionCelulares.style.display = 'block';
        sectionAccesorios.style.display = 'none';
    } else if (categoriaActiva === 'accesorios') {
        sectionCelulares.style.display = 'none';
        sectionAccesorios.style.display = 'block';
    } else {
        sectionCelulares.style.display = 'block';
        sectionAccesorios.style.display = 'block';
    }

    // Renderizar Celulares Grid
    if (celularesList.length === 0) {
        gridCelulares.innerHTML = `<div class="empty-state" style="grid-column: 1 / -1; padding: 2.5rem 1.5rem; text-align: center; color: var(--text-secondary);">
            <div style="font-size: 2rem; margin-bottom: 0.5rem;">📱</div>
            <strong style="color: var(--text-main); display: block; margin-bottom: 0.35rem;">No encontramos celulares</strong>
            <p style="margin-bottom: 1rem;">Probá con otra búsqueda, quitá el filtro de stock o limpiá los filtros.</p>
            <button type="button" class="btn btn-secondary" data-action="limpiar-filtros">Limpiar filtros</button>
        </div>`;
    } else {
        gridCelulares.innerHTML = celularesList.map(p => crearTarjetaProducto(p)).join('');
    }

    // Renderizar Accesorios agrupados por subcategoría
    if (accesoriosList.length === 0) {
        containerAccesoriosSubcats.innerHTML = `<div class="empty-state" style="padding: 2.5rem 1.5rem; text-align: center; color: var(--text-secondary);">
            <div style="font-size: 2rem; margin-bottom: 0.5rem;">🎧</div>
            <strong style="color: var(--text-main); display: block; margin-bottom: 0.35rem;">No encontramos accesorios</strong>
            <p style="margin-bottom: 1rem;">Probá con otra búsqueda, quitá el filtro de stock o limpiá los filtros.</p>
            <button type="button" class="btn btn-secondary" data-action="limpiar-filtros">Limpiar filtros</button>
        </div>`;
    } else {
        // Agrupar accesorios por subcategoría
        const grupos = {};
        accesoriosList.forEach(acc => {
            let sub = acc.subcategoriaNombre || acc.subcategoria || 'General';
            if (typeof sub === 'object' && sub !== null) {
                sub = sub.nombre || 'General';
            }
            const subStr = String(sub).trim() || 'General';
            if (!grupos[subStr]) grupos[subStr] = [];
            grupos[subStr].push(acc);
        });

        let htmlGrupos = '';
        for (const [subcatNombre, items] of Object.entries(grupos)) {
            htmlGrupos += `
                <div class="subcat-group-wrapper" style="margin-bottom: 1.5rem;">
                    <div class="subcat-group-title">
                        📁 ${escapeHtml(subcatNombre)} <span>${items.length}</span>
                    </div>
                    <div class="product-grid" style="display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 1.5rem;">
                        ${items.map(p => crearTarjetaProducto(p)).join('')}
                    </div>
                </div>
            `;
        }
        containerAccesoriosSubcats.innerHTML = htmlGrupos;
    }
}

function crearTarjetaProducto(p) {
    const stockActual = p.stock !== undefined ? p.stock : 0;
    const esAgotado = stockActual <= 0;
    const esStockBajo = !esAgotado && esStockCritico(p);

    let imagenDefault = 'https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=400&auto=format&fit=crop&q=80';
    if (p.imagenUrl && p.imagenUrl.trim() !== '') {
        imagenDefault = p.imagenUrl.startsWith('http://localhost:8080/api/productos/')
            ? p.imagenUrl.replace('/api/productos/', '/api/imagenes/')
            : p.imagenUrl;
    }

    let badgeHtml = '';
    if (p._tipo === 'celular') {
        badgeHtml = `<span class="badge badge-active" style="background: rgba(56, 189, 248, 0.15); color: var(--accent-cyan); border-color: rgba(56,189,248,0.3);">Celular</span>`;
        const subCelular = obtenerNombreSubcategoria(p);
        if (subCelular) {
            badgeHtml += ` <span class="badge" style="background: rgba(99, 102, 241, 0.15); color: #A5B4FC; border-color: rgba(99, 102, 241, 0.35);">${escapeHtml(subCelular)}</span>`;
        }
    } else {
        const sub = p.subcategoriaNombre || p.subcategoria || 'Accesorio';
        badgeHtml = `<span class="badge" style="background: rgba(236, 72, 153, 0.15); color: #ec4899; border-color: rgba(236,72,153,0.3);">${escapeHtml(sub)}</span>`;
    }

    if (esAgotado) {
        badgeHtml += ` <span class="badge" style="background: rgba(244, 63, 94, 0.2); color: var(--danger-rose); border-color: rgba(244, 63, 94, 0.4); font-weight: 700; box-shadow: 0 0 10px rgba(244,63,94,0.3);">AGOTADO</span>`;
    } else if (esStockBajo) {
        badgeHtml += ` <span class="badge badge-warning" style="margin-left: 0.25rem;">Stock Bajo</span>`;
    }

    const idProd = p.idProducto ?? p.id;
    const tipoProducto = p._tipo || '';
    const idAttr = escapeHtml(String(idProd));
    const tipoAttr = escapeHtml(String(tipoProducto));

    const botonAgregarHtml = esAgotado 
        ? `<button type="button" class="btn btn-secondary" style="padding: 0.5rem 1rem; font-size: 0.75rem; opacity: 0.5; cursor: not-allowed;" disabled>🚫 Agotado</button>`
        : `<button type="button" class="btn btn-primary" style="padding: 0.5rem 1rem; font-size: 0.75rem;" data-action="agregar-carrito" data-product-id="${idAttr}" data-product-tipo="${tipoAttr}">🛒 Agregar</button>`;

    return `
        <div class="product-card" data-action="abrir-detalle-producto" data-product-id="${idAttr}" data-product-tipo="${tipoAttr}" ${esAgotado ? 'style="opacity: 0.85; cursor: pointer;"' : 'style="cursor: pointer;"'}>
            <div class="product-card-img-container">
                <div class="product-card-badge">${badgeHtml}</div>
                <img src="${escapeHtml(imagenDefault)}" alt="${escapeHtml(p.nombre)}" class="product-card-img" data-img-fallback="product-card">
            </div>
            <div class="product-card-body">
                <div class="product-card-brand">${escapeHtml(p.marca || 'Genérica')}</div>
                <div class="product-card-title">${escapeHtml(p.nombre)}</div>
                <div class="product-card-desc" title="${escapeHtml(p.descripcion || '')}">${escapeHtml(p.descripcion || 'Sin descripción disponible.')}</div>
                <div class="product-card-footer">
                    <div class="product-card-price">$${Number(p.precio || 0).toLocaleString('es-ES', { minimumFractionDigits: 2 })}</div>
                    <div>
                        ${botonAgregarHtml}
                    </div>
                </div>
            </div>
        </div>
    `;
}

function actualizarMetricas(productos) {
    const total = productos.length;
    const incluyeEstadoActivo = productos.some(p => Object.prototype.hasOwnProperty.call(p, 'activo'));
    const activos = productos.filter(p => p.activo).length;

    document.getElementById('metric-total').textContent = total;
    document.getElementById('metric-activos').textContent =
        (total > 0 && !incluyeEstadoActivo) ? '—' : activos;
}

function actualizarContadorStockCritico() {
    const todos = [...celularesGlobal, ...accesoriosGlobal];
    const criticos = todos.filter(p => esStockCritico(p));
    const badgeEl = document.getElementById('adminStockCriticoCount');
    if (badgeEl) {
        badgeEl.textContent = criticos.length;
    }
}

function escapeHtml(str) {
    if (!str) return '';
    return str.replace(/[&<>'"]/g, 
        tag => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }[tag] || tag)
    );
}


function normalizarIdDataset(valor) {
    if (valor === undefined || valor === null) return valor;
    const texto = String(valor).trim();
    return /^-?\d+$/.test(texto) ? Number(texto) : texto;
}

/**
 * Normaliza el identificador de un producto a un tipo consistente (número si es
 * numérico, string en caso contrario). Evita duplicados y fallos de eliminación
 * provocados por comparaciones estrictas entre IDs heredados string vs numéricos.
 */
function normalizarIdProducto(id) {
    if (id === undefined || id === null) return null;
    const texto = String(id).trim();
    if (!texto) return null;
    return /^-?\d+$/.test(texto) ? Number(texto) : texto;
}

function obtenerProductoPorIdTipo(id, tipo) {
    const idTexto = String(normalizarIdDataset(id));
    const celulares = (celularesGlobal !== undefined && Array.isArray(celularesGlobal)) ? celularesGlobal : [];
    const accesorios = (accesoriosGlobal !== undefined && Array.isArray(accesoriosGlobal)) ? accesoriosGlobal : [];
    let coleccion;
    if (tipo === 'celular') {
        coleccion = celulares;
    } else if (tipo === 'accesorio') {
        coleccion = accesorios;
    } else {
        coleccion = [...celulares, ...accesorios];
    }
    return coleccion.find(p => String(p.idProducto ?? p.id) === idTexto);
}

function obtenerUsuarioPorId(id) {
    const idTexto = String(normalizarIdDataset(id));
    const usuarios = (usuariosGlobal !== undefined && Array.isArray(usuariosGlobal)) ? usuariosGlobal : [];
    return usuarios.find(u => String(u.idUsuario ?? u.id) === idTexto);
}

function obtenerClientePorId(id) {
    const idTexto = String(normalizarIdDataset(id));
    const clientes = (clientesGlobal !== undefined && Array.isArray(clientesGlobal)) ? clientesGlobal : [];
    return clientes.find(c => String(c.idCliente ?? c.id) === idTexto);
}

// --- Control de acceso a la compra (solo ROLE_CLIENTE) ---
let accionPendienteCheckout = null;

function normalizarRol(rol) {
    if (!rol) return '';
    return String(rol).startsWith('ROLE_') ? String(rol) : 'ROLE_' + String(rol);
}

// Claves de sesión: viven exclusivamente en sessionStorage (mueren al cerrar
// la pestaña/navegador). Las claves heredadas de localStorage solo se limpian.
const CLAVES_AUTH_STORAGE = [
    'sintaxis_token',
    'sintaxis_rol',
    'sintaxis_role',
    'sintaxis_email',
    'sintaxis_user',
    'sintaxis_idCliente',
    'sintaxis_esVip',
    'sintaxis_puntos',
    'sintaxis_puntosParaVip',
    'sintaxis_sesion_expira'
];

const CLAVES_AUTH_LEGADAS_LOCALSTORAGE = [
    ...CLAVES_AUTH_STORAGE,
    'sintaxis_session_expira'
];
const CLAVES_AUTH_LEGADAS_SESSIONSTORAGE = ['sintaxis_session_expira'];

const SESION_EXPIRA_KEY = 'sintaxis_sesion_expira';
const SESION_MAX_INACTIVIDAD_MS = 5 * 60 * 1000;
const CLAVE_PROPIETARIO_CARRITO_LEGADO = 'sintaxis_carrito_legado_owner';
const PREFIJOS_STORAGE_PAGO_LEGADO = [
    'sintaxis_brand_',
    'sintaxis_brand',
    'sintaxis_card',
    'sintaxis_cvv',
    'sintaxis_cbu',
    'sintaxis_pago_',
    'sintaxis_payment'
];

/**
 * Purga cualquier dato de pago/franquicia legado que haya quedado persistido.
 * Soporta implementaciones de Storage con length/key (navegador real).
 */
function limpiarClavesPagoLegadasEnStorage(storage) {
    if (!storage || typeof storage.getItem !== 'function') return;
    const aEliminar = [];
    PREFIJOS_STORAGE_PAGO_LEGADO.forEach(claveExacta => {
        if (storage.getItem(claveExacta) !== null) aEliminar.push(claveExacta);
    });
    const longitud = Number(storage.length) || 0;
    if (typeof storage.key === 'function') {
        for (let i = 0; i < longitud; i++) {
            const clave = storage.key(i);
            if (!clave) continue;
            if (PREFIJOS_STORAGE_PAGO_LEGADO.some(prefijo => clave.startsWith(prefijo))) {
                aEliminar.push(clave);
            }
        }
    }
    [...new Set(aEliminar)].forEach(clave => storage.removeItem(clave));
}

/**
 * Captura únicamente el id dueño de un carrito legado (para compararlo tras un
 * login real; nunca autentica ni resuelve identidad) y elimina las claves de
 * auth heredadas de localStorage sin restaurar sesiones viejas.
 */
function limpiarAuthLegadoAlCargar() {
    const hayCarritoLegado = localStorage.getItem('sintaxis_carrito') !== null
        || localStorage.getItem('carrito') !== null;
    if (hayCarritoLegado && localStorage.getItem(CLAVE_PROPIETARIO_CARRITO_LEGADO) === null) {
        // Solo se guarda como referencia para validar tras un login real; el
        // carrito legado nunca se muestra ni se asocia antes de autenticar.
        const idLegado = (localStorage.getItem('sintaxis_idCliente') || '').trim();
        localStorage.setItem(CLAVE_PROPIETARIO_CARRITO_LEGADO, idLegado);
    }
    CLAVES_AUTH_LEGADAS_LOCALSTORAGE.forEach(clave => localStorage.removeItem(clave));
    CLAVES_AUTH_LEGADAS_SESSIONSTORAGE.forEach(clave => sessionStorage.removeItem(clave));
    limpiarClavesPagoLegadasEnStorage(localStorage);
    limpiarClavesPagoLegadasEnStorage(sessionStorage);
}

/**
 * Valida que la sesión en sessionStorage tenga token, rol y una marca de
 * expiración futura. Sesiones sin timestamp o vencidas se consideran inválidas.
 */
function sesionPersistidaVigente() {
    const token = (sessionStorage.getItem('sintaxis_token') || '').trim();
    const rol = normalizarRol(sessionStorage.getItem('sintaxis_rol'));
    if (!token || !rol) return false;
    const expira = Number(sessionStorage.getItem(SESION_EXPIRA_KEY));
    if (!Number.isFinite(expira) || expira <= 0) return false;
    return Date.now() < expira;
}

/**
 * Elimina todas las claves de autenticación de sessionStorage y cualquier
 * remanente legado en localStorage. No toca el carrito del usuario.
 */
function limpiarAuthLocalStorage() {
    CLAVES_AUTH_STORAGE.forEach(clave => sessionStorage.removeItem(clave));
    CLAVES_AUTH_LEGADAS_SESSIONSTORAGE.forEach(clave => sessionStorage.removeItem(clave));
    CLAVES_AUTH_LEGADAS_LOCALSTORAGE.forEach(clave => localStorage.removeItem(clave));
    limpiarClavesPagoLegadasEnStorage(localStorage);
    limpiarClavesPagoLegadasEnStorage(sessionStorage);
}

/**
 * Devuelve true si hay claves de identidad persistidas sin un token válido
 * (estado huérfano a limpiar).
 */
function tieneClavesAuthSinToken() {
    return CLAVES_AUTH_STORAGE.some(clave => {
        if (clave === 'sintaxis_token') return false;
        const valor = sessionStorage.getItem(clave);
        return valor !== null && valor !== '';
    });
}

function esClienteAutenticado() {
    const token = (sessionStorage.getItem('sintaxis_token') || '').trim();
    const rol = normalizarRol(sessionStorage.getItem('sintaxis_rol'));
    return token !== '' && rol === 'ROLE_CLIENTE';
}

// Limpieza de arranque: nunca rehidrata auth desde localStorage.
limpiarAuthLegadoAlCargar();

/**
 * Bloquea cualquier acción de compra si no hay una sesión ROLE_CLIENTE.
 * Guarda la acción intentada para reanudarla automáticamente tras el login/registro.
 */
function exigirClienteParaComprar(accion) {
    if (esClienteAutenticado()) {
        return true;
    }

    const token = sessionStorage.getItem('sintaxis_token');
    if (token) {
        mostrarToast('Solo una cuenta de cliente puede comprar. Iniciá sesión con tu cuenta de cliente.', 'error');
        return false;
    }

    accionPendienteCheckout = typeof accion === 'function' ? accion : null;
    mostrarToast('Para comprar debés iniciar sesión o registrarte como cliente.', 'error');
    toggleLoginModal(true);
    return false;
}

function reanudarAccionPendiente() {
    const accion = accionPendienteCheckout;
    accionPendienteCheckout = null;
    if (typeof accion === 'function') {
        setTimeout(accion, 250);
    }
}

function cancelarAccionPendiente() {
    accionPendienteCheckout = null;
}

// --- Fidelización / VIP ---
const DESCUENTO_VIP = 0.10;

function esClienteVip() {
    return sessionStorage.getItem('sintaxis_esVip') === 'true';
}

function formatearMoneda(valor) {
    return '$' + Number(valor || 0).toLocaleString('es-ES', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/**
 * Calcula el resumen económico del carrito. El backend vuelve a calcular los
 * precios y el descuento VIP, por lo que esto es solo una previsualización.
 */
function calcularResumenCarrito(items, vip, tasaDescuento = DESCUENTO_VIP) {
    const lista = Array.isArray(items) ? items : [];
    const subtotal = lista.reduce((sum, item) => sum + (Number(item.precio) || 0) * (Number(item.cantidad) || 0), 0);
    const descuento = vip ? subtotal * tasaDescuento : 0;
    const total = Math.max(0, subtotal - descuento);
    return {
        subtotal: Number(subtotal.toFixed(2)),
        descuento: Number(descuento.toFixed(2)),
        total: Number(total.toFixed(2)),
        items: lista.reduce((sum, item) => sum + (Number(item.cantidad) || 0), 0)
    };
}

function calcularProgresoVip(puntos, objetivo) {
    const puntosActuales = Math.max(0, Number(puntos) || 0);
    const meta = Math.max(1, Number(objetivo) || 100);
    const alcanzado = puntosActuales >= meta;
    const porcentaje = Math.min(100, Math.round((puntosActuales / meta) * 100));
    return {
        puntos: puntosActuales,
        objetivo: meta,
        porcentaje,
        faltan: alcanzado ? 0 : Math.max(0, meta - puntosActuales),
        alcanzado
    };
}

/**
 * Refresca el estado VIP del cliente desde el backend para que el carrito
 * muestre el descuento real antes de confirmar la compra.
 */
async function sincronizarEstadoVipCliente() {
    if (!esClienteAutenticado()) return;
    const token = sessionStorage.getItem('sintaxis_token');
    try {
        const res = await fetch('/api/clientes/mi-perfil', {
            headers: { 'Authorization': 'Bearer ' + token }
        });
        if (!res.ok) return;
        const perfil = await res.json();
        sessionStorage.setItem('sintaxis_esVip', perfil.esVip === true ? 'true' : 'false');
        if (perfil.puntosAcumulados !== undefined && perfil.puntosAcumulados !== null) {
            sessionStorage.setItem('sintaxis_puntos', String(perfil.puntosAcumulados));
        }
        if (perfil.puntosParaVip !== undefined && perfil.puntosParaVip !== null) {
            sessionStorage.setItem('sintaxis_puntosParaVip', String(perfil.puntosParaVip));
        }
        renderizarCarrito();
    } catch (error) {
        console.warn('No se pudo actualizar el estado VIP del cliente:', error);
    }
}

// --- Carrito de Compras ---
/**
 * Normaliza los ítems persistidos: consolida IDs a tipo consistente, descarta
 * entradas inválidas (cantidad <= 0 o sin producto) y fusiona duplicados del
 * mismo producto sumando la cantidad. Al fusionar, el precio y los metadatos de
 * la última aparición prevalecen (la más reciente, que refleja el estado actual
 * del producto en backend).
 */
function crearItemCarritoSanitizado(item, cantidadForzada = null) {
    if (!item || typeof item !== 'object') return null;
    const id = normalizarIdProducto(item.idProducto ?? item.id);
    if (id === null || id === '') return null;
    const cantidad = Math.floor(Number(cantidadForzada !== null ? cantidadForzada : item.cantidad));
    if (!Number.isFinite(cantidad) || cantidad <= 0) return null;
    const precio = Number(item.precio);
    const limpio = {
        idProducto: id,
        nombre: typeof item.nombre === 'string' ? item.nombre : String(item.nombre ?? ''),
        precio: Number.isFinite(precio) && precio >= 0 ? precio : 0,
        cantidad
    };
    if (typeof item.imagenUrl === 'string' && item.imagenUrl.trim()) {
        limpio.imagenUrl = item.imagenUrl.trim();
    }
    const stock = Number(item.stock);
    if (Number.isFinite(stock) && stock >= 0) {
        limpio.stock = stock;
    }
    return limpio;
}

/**
 * Normaliza y sanitiza los ítems persistidos con una lista blanca estricta de
 * campos de producto. Cualquier metadato de pago inyectado (tarjeta, CVV,
 * vencimiento, CBU, tokens) se descarta antes de persistir o renderizar.
 */
function normalizarCarritoPersistido(items) {
    if (!Array.isArray(items)) return [];
    const porId = new Map();
    for (const item of items) {
        const limpio = crearItemCarritoSanitizado(item);
        if (!limpio) continue;
        const existente = porId.get(limpio.idProducto);
        if (existente) {
            porId.set(limpio.idProducto, {
                ...existente,
                ...limpio,
                cantidad: existente.cantidad + limpio.cantidad
            });
        } else {
            porId.set(limpio.idProducto, limpio);
        }
    }
    return Array.from(porId.values());
}

const CLAVES_CARRITO_LEGADO = ['sintaxis_carrito', 'carrito'];
const PREFIJO_CARRITO_USUARIO = 'carrito_';

/**
 * Identidad no sensible del cliente autenticado para aislar su carrito:
 * idCliente o email. Nunca usa el JWT como identificador de almacenamiento.
 */
function obtenerIdentidadCarrito() {
    if (!esClienteAutenticado()) return null;
    const idCliente = (sessionStorage.getItem('sintaxis_idCliente') || '').trim();
    if (idCliente) return idCliente;
    const email = (sessionStorage.getItem('sintaxis_email') || '').trim().toLowerCase();
    return email || null;
}

function obtenerClaveCarritoUsuario() {
    const identidad = obtenerIdentidadCarrito();
    return identidad ? PREFIJO_CARRITO_USUARIO + identidad : null;
}

function limpiarCarritoLegado() {
    CLAVES_CARRITO_LEGADO.forEach(clave => localStorage.removeItem(clave));
    localStorage.removeItem(CLAVE_PROPIETARIO_CARRITO_LEGADO);
}

/**
 * Limpia la clave de carrito que corresponda a los datos de identidad de la
 * sesión inválida aunque falte el rol, para no dejar restos antes de renderizar.
 */
function limpiarCarritoDeIdentidadEnSesion() {
    const idCliente = (sessionStorage.getItem('sintaxis_idCliente') || '').trim();
    const email = (sessionStorage.getItem('sintaxis_email') || '').trim().toLowerCase();
    const identidad = idCliente || email;
    if (identidad) localStorage.removeItem(PREFIJO_CARRITO_USUARIO + identidad);
    limpiarCarritoLegado();
}

/**
 * Resuelve una sola vez el carrito global legado únicamente tras autenticación
 * real y solo si el idCliente autenticado coincide con el dueño capturado. Si
 * no coincide o se desconoce el dueño, se descarta sin asignarlo a nadie.
 */
function resolverCarritoLegadoAUsuarioActual(claveUsuario) {
    if (!claveUsuario) return;
    const hayLegado = CLAVES_CARRITO_LEGADO.some(clave => localStorage.getItem(clave) !== null);
    if (!hayLegado) {
        localStorage.removeItem(CLAVE_PROPIETARIO_CARRITO_LEGADO);
        return;
    }
    const idActual = (sessionStorage.getItem('sintaxis_idCliente') || '').trim();
    const propietario = localStorage.getItem(CLAVE_PROPIETARIO_CARRITO_LEGADO);
    if (localStorage.getItem(claveUsuario) === null
        && idActual
        && propietario !== null
        && propietario === idActual) {
        for (const claveLegado of CLAVES_CARRITO_LEGADO) {
            const valor = localStorage.getItem(claveLegado);
            if (valor !== null) {
                localStorage.setItem(claveUsuario, valor);
                break;
            }
        }
    }
    limpiarCarritoLegado();
}

/**
 * Carga el carrito desde localStorage con parseo seguro y normalización, y
 * persiste de vuelta la versión sanitizada. Sin sesión válida no se usa ni se
 * toca el carrito legado (nunca hay invitados).
 */
function cargarCarritoDesdeStorage() {
    const claveUsuario = obtenerClaveCarritoUsuario();
    if (!claveUsuario) {
        return [];
    }
    if (!sesionPersistidaVigente()) {
        return [];
    }
    resolverCarritoLegadoAUsuarioActual(claveUsuario);
    const crudo = localStorage.getItem(claveUsuario);
    if (!crudo) return [];
    let parseado;
    try {
        parseado = JSON.parse(crudo);
    } catch (e) {
        parseado = null;
    }
    const normalizado = normalizarCarritoPersistido(parseado);
    localStorage.setItem(claveUsuario, JSON.stringify(normalizado));
    return normalizado;
}

function activarCarritoDeUsuarioActual() {
    carrito = cargarCarritoDesdeStorage();
    actualizarContadorCarrito();
    renderizarCarrito();
}

let carrito = cargarCarritoDesdeStorage();

function toggleCartDrawer() {
    const drawer = document.getElementById('cartDrawer');
    if (!drawer) return;

    // Cerrar siempre está permitido.
    if (drawer.classList.contains('open')) {
        drawer.classList.remove('open');
        return;
    }

    if (!exigirClienteParaComprar(() => toggleCartDrawer())) {
        return;
    }
    drawer.classList.add('open');
    void sincronizarEstadoVipCliente();
}

function vaciarCarrito() {
    const claveUsuario = obtenerClaveCarritoUsuario();
    carrito = [];
    if (claveUsuario) localStorage.removeItem(claveUsuario);
    limpiarCarritoLegado();
    const badge = document.getElementById('cart-badge');
    if (badge) badge.textContent = '0';
    renderizarCarrito();
    const drawer = document.getElementById('cartDrawer');
    if (drawer) drawer.classList.remove('open');
}

function guardarCarrito() {
    const claveUsuario = obtenerClaveCarritoUsuario();
    if (!claveUsuario) {
        carrito = [];
        return;
    }
    // Lista blanca también al persistir: ningún metadato ajeno al producto
    // (por ejemplo datos de pago) debe llegar a localStorage.
    carrito = normalizarCarritoPersistido(carrito);
    localStorage.setItem(claveUsuario, JSON.stringify(carrito));
    actualizarContadorCarrito();
    renderizarCarrito();
}

function actualizarContadorCarrito() {
    const totalItems = carrito.reduce((sum, item) => sum + item.cantidad, 0);
    const badge = document.getElementById('cart-badge');
    if (!badge) return;
    badge.textContent = totalItems;
    badge.classList.remove('cart-badge-pulse');
    // Fuerza el reinicio de la animación en cada cambio del carrito.
    void badge.offsetWidth;
    badge.classList.add('cart-badge-pulse');
}

function agregarAlCarrito(producto) {
    if (!exigirClienteParaComprar(() => agregarAlCarrito(producto))) {
        return false;
    }

    const idProd = normalizarIdProducto(producto.idProducto ?? producto.id);
    if (idProd === null) {
        mostrarToast('No se pudo identificar el producto.', 'error');
        return false;
    }
    const existente = carrito.find(item => normalizarIdProducto(item.idProducto ?? item.id) === idProd);

    const stockDisponible = producto.stock !== undefined ? producto.stock : 999;

    if (existente) {
        if (existente.cantidad < stockDisponible) {
            existente.cantidad++;
            mostrarToast(`Se agregó otra unidad de "${producto.nombre}" al carrito.`, 'success');
        } else {
            mostrarToast(`Stock máximo alcanzado (${stockDisponible} unidades disponibles).`, 'error');
            return false;
        }
    } else if (stockDisponible > 0) {
        const nuevoItem = crearItemCarritoSanitizado({
            idProducto: idProd,
            nombre: producto.nombre,
            precio: producto.precio,
            imagenUrl: producto.imagenUrl,
            stock: producto.stock
        }, 1);
        if (!nuevoItem) {
            mostrarToast('El producto no tiene datos válidos para agregarse.', 'error');
            return false;
        }
        carrito.push(nuevoItem);
        mostrarToast(`"${producto.nombre}" añadido al carrito.`, 'success');
    } else {
        mostrarToast(`Lo sentimos, "${producto.nombre}" está agotado.`, 'error');
        return false;
    }
    guardarCarrito();
    
    const drawer = document.getElementById('cartDrawer');
    if (!drawer.classList.contains('open')) {
        toggleCartDrawer();
    }
    return true;
}

function cambiarCantidad(idProducto, delta) {
    const idNorm = normalizarIdProducto(idProducto);
    if (idNorm === null) return;
    const index = carrito.findIndex(item => normalizarIdProducto(item.idProducto ?? item.id) === idNorm);
    if (index !== -1) {
        const item = carrito[index];
        const stockDispo = item.stock !== undefined ? item.stock : 999;

        const nuevaCantidad = item.cantidad + delta;
        if (nuevaCantidad <= 0) {
            carrito.splice(index, 1);
            mostrarToast(`Producto eliminado del carrito.`, 'info');
        } else if (nuevaCantidad > stockDispo) {
            mostrarToast(`Stock insuficiente. Solo hay ${stockDispo} unidades disponibles.`, 'error');
            item.cantidad = stockDispo;
        } else {
            item.cantidad = nuevaCantidad;
        }
        guardarCarrito();
    }
}

function eliminarDelCarrito(idProducto) {
    const idNorm = normalizarIdProducto(idProducto);
    if (idNorm === null) return;
    carrito = carrito.filter(item => normalizarIdProducto(item.idProducto ?? item.id) !== idNorm);
    guardarCarrito();
}

function renderizarCarrito() {
    const container = document.getElementById('cartItemsContainer');
    const totalAmountEl = document.getElementById('cartTotalAmount');
    const subtotalEl = document.getElementById('cartSubtotalAmount');
    const discountRow = document.getElementById('cartDiscountRow');
    const discountEl = document.getElementById('cartDiscountAmount');
    const vipHint = document.getElementById('cartVipHint');
    const auditNotice = document.getElementById('cartAuditNotice');
    const auditTotalEl = document.getElementById('cartAuditTotal');
    if (!container) return;

    if (carrito.length === 0) {
        if (auditNotice) auditNotice.style.display = 'none';
        container.innerHTML = `
            <div class="empty-state" style="padding: 2rem 1rem;">
                <div style="font-size: 2.25rem; margin-bottom: 0.5rem;">🛒</div>
                <strong style="display: block; color: var(--text-main); margin-bottom: 0.35rem;">Tu carrito está vacío</strong>
                <p style="margin: 0 auto; max-width: 260px;">Explorá el catálogo y sumá tus productos favoritos para comenzar.</p>
                <div class="cart-empty-actions">
                    <button type="button" class="btn btn-primary" data-action="cerrar-carrito-ver-catalogo">🛍️ Ver catálogo</button>
                </div>
            </div>
        `;
        if (totalAmountEl) totalAmountEl.textContent = '$0.00';
        if (subtotalEl) subtotalEl.textContent = '$0.00';
        if (discountRow) discountRow.style.display = 'none';
        if (vipHint) vipHint.style.display = 'none';
        return;
    }

    container.innerHTML = carrito.map(item => {
        const img = item.imagenUrl || 'https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=100&auto=format&fit=crop&q=60';
        const idProd = item.idProducto || item.id;

        return `
            <div class="cart-item">
                <img src="${escapeHtml(img)}" alt="${escapeHtml(item.nombre)}" data-img-fallback="hide">

                <div class="cart-item-details">
                    <div class="cart-item-title">${escapeHtml(item.nombre)}</div>
                    <div class="cart-item-price">$${Number(item.precio).toLocaleString('es-ES', { minimumFractionDigits: 2 })} c/u</div>
                    <div class="cart-item-controls">
                        <button type="button" class="qty-btn" data-action="cart-cantidad" data-id="${escapeHtml(String(idProd))}" data-delta="-1" aria-label="Quitar una unidad">-</button>
                        <span class="mono" style="font-size: 0.8rem; font-weight: 600;">${item.cantidad}</span>
                        <button type="button" class="qty-btn" data-action="cart-cantidad" data-id="${escapeHtml(String(idProd))}" data-delta="1" aria-label="Agregar una unidad">+</button>
                        <button type="button" class="btn btn-secondary btn-remove" style="padding: 0.1rem 0.4rem; font-size: 0.7rem; margin-left: auto; color: var(--accent-magenta); border-color: var(--accent-magenta-line);" data-action="cart-eliminar" data-id="${escapeHtml(String(idProd))}">Eliminar</button>
                    </div>
                </div>
            </div>
        `;
    }).join('');

    const vip = esClienteVip();
    const resumen = calcularResumenCarrito(carrito, vip);
    if (subtotalEl) subtotalEl.textContent = formatearMoneda(resumen.subtotal);
    if (totalAmountEl) totalAmountEl.textContent = formatearMoneda(resumen.total);
    if (discountRow) discountRow.style.display = vip ? 'flex' : 'none';
    if (discountEl) discountEl.textContent = '-' + formatearMoneda(resumen.descuento);

    if (auditNotice) {
        auditNotice.style.display = 'block';
        if (auditTotalEl) auditTotalEl.textContent = formatearMoneda(resumen.total);
    }

    if (vipHint) {
        if (vip) {
            vipHint.textContent = '👑 Beneficio VIP aplicado: 10% de descuento sobre el subtotal.';
            vipHint.style.display = 'block';
        } else {
            const puntos = Number(sessionStorage.getItem('sintaxis_puntos') || 0);
            const objetivo = Number(sessionStorage.getItem('sintaxis_puntosParaVip') || 100);
            const progreso = calcularProgresoVip(puntos, objetivo);
            vipHint.textContent = progreso.faltan > 0
                ? `Te faltan ${progreso.faltan} puntos para el descuento VIP del 10%.`
                : '¡Ya alcanzaste el nivel VIP!';
            vipHint.style.display = 'block';
        }
    }
}

function finalizarCompra() {
    if (!exigirClienteParaComprar(() => finalizarCompra())) {
        return;
    }
    if (carrito.length === 0) {
        alert('El carrito está vacío.');
        return;
    }
    mostrarRevisionCompra();
}

function formatearMetodoPago(metodo, idVenta = null) {
    if (!metodo) return '💵 Efectivo';
    const m = metodo.toUpperCase();

    if (m === 'EFECTIVO') return '💵 Efectivo';
    if (m === 'TARJETA') return '💳 Tarjeta Bancaria';
    if (m === 'TRANSFERENCIA') return '🏦 Transferencia Bancaria';
    if (m === 'MERCADO_PAGO_CREDITO') return '💳 Tarjeta de Crédito';
    if (m === 'MERCADO_PAGO_DEBITO') return '💳 Tarjeta de Débito';
    if (m === 'MERCADO_PAGO_TRANSFERENCIA') return '🏦 Transferencia Bancaria';
    if (m === 'MERCADO_PAGO_QR' || m === 'QR' || m === 'PAGO_QR' || m === 'BILLETERA_QR') return '📱 Billetera Digital / QR';
    return metodo;
}

const METODOS_MERCADO_PAGO_ONLINE = new Set([
    'MERCADO_PAGO_CREDITO',
    'MERCADO_PAGO_DEBITO',
    'MERCADO_PAGO_QR'
]);

// === Idempotencia de checkout (clave por intento) ===
// Clave Idempotency-Key reutilizada entre reintentos del mismo carrito. El
// backend la usa para no duplicar la venta ni el decremento de stock ante
// dobles envíos, reintentos de red o clics concurrentes.
let claveIdempotenciaCheckout = null;
let huellaCarritoClave = null;

let secuenciaClaveIdempotencia = 0;

function generarClaveIdempotencia() {
    if (typeof crypto !== 'undefined' && crypto) {
        if (typeof crypto.randomUUID === 'function') {
            return crypto.randomUUID();
        }
        if (typeof crypto.getRandomValues === 'function') {
            const bytes = new Uint8Array(16);
            crypto.getRandomValues(bytes);
            const sufijo = Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
            return 'idem-' + Date.now().toString(36) + '-' + sufijo;
        }
    }
    // Último recurso sin Web Crypto disponible (entornos muy antiguos o tests):
    // combinación de marca temporal y contador, sin generador aleatorio inseguro.
    secuenciaClaveIdempotencia = (secuenciaClaveIdempotencia + 1) % 1000000;
    return 'idem-' + Date.now().toString(36) + '-' + secuenciaClaveIdempotencia.toString(36);
}

function resetearClaveIdempotencia() {
    claveIdempotenciaCheckout = null;
    huellaCarritoClave = null;
}

async function procesarCompraConMetodo(metodoPago) {
    // Regla de negocio: solo un cliente autenticado puede completar la compra.
    if (!esClienteAutenticado()) {
        exigirClienteParaComprar(() => { void procesarCompraConMetodo(metodoPago); });
        return;
    }

    // Evita dobles envíos (doble clic / doble Enter) que crearían dos ventas.
    if (procesarCompraConMetodo.enCurso) {
        return;
    }
    procesarCompraConMetodo.enCurso = true;

    const botonesCompra = (typeof document !== 'undefined'
        && document
        && typeof document.querySelectorAll === 'function')
        ? document.querySelectorAll('[data-action="finalizar-compra"]')
        : [];
    if (botonesCompra && typeof botonesCompra.forEach === 'function') {
        botonesCompra.forEach(btn => { btn.disabled = true; });
    }

    try {
        const token = sessionStorage.getItem('sintaxis_token');

        let metodoNorm = metodoPago ? metodoPago.toUpperCase() : 'EFECTIVO';
        if (metodoNorm.includes('QR') || metodoNorm === 'QR' || metodoNorm === 'PAGO_QR') {
            metodoNorm = 'MERCADO_PAGO_QR';
        }

        const metodosPermitidos = [
            'EFECTIVO',
            'MERCADO_PAGO_CREDITO',
            'MERCADO_PAGO_DEBITO',
            'MERCADO_PAGO_TRANSFERENCIA',
            'MERCADO_PAGO_QR'
        ];
        const metodoFinal = metodosPermitidos.includes(metodoNorm) ? metodoNorm : 'EFECTIVO';
        const esPagoOnline = METODOS_MERCADO_PAGO_ONLINE.has(metodoFinal);

        // Preflight: no crear una venta pendiente si Mercado Pago no está configurado.
        if (esPagoOnline) {
            const estadoMp = await consultarEstadoMercadoPago(token);
            if (!estadoMp.configurado) {
                alert('Mercado Pago no está configurado en este entorno.\n\n' +
                    'Para probar tarjeta o QR en local, activá MP_SIMULATION_ENABLED=true, ' +
                    'asegurate de que el perfil "dev" esté activo (spring.profiles.default=dev) y reiniciá el backend.\n' +
                    'También podés usar Efectivo o Transferencia.');
                return;
            }
        }

        const detallesRequest = carrito.map(item => ({
            idProducto: normalizarIdProducto(item.idProducto ?? item.id),
            cantidad: item.cantidad
        }));

        // Clave de idempotencia: se genera una vez por intento y se reutiliza en
        // reintentos del mismo carrito/método. Si el carrito cambia, se genera otra.
        const huellaActual = JSON.stringify(detallesRequest) + '|' + metodoFinal;
        if (!claveIdempotenciaCheckout || huellaCarritoClave !== huellaActual) {
            claveIdempotenciaCheckout = generarClaveIdempotencia();
            huellaCarritoClave = huellaActual;
        }
        const idempotencyKey = claveIdempotenciaCheckout;

        // Para ROLE_CLIENTE el backend ignora el idCliente y usa el perfil del JWT.
        const ventaPayload = {
            metodoPago: metodoFinal,
            estado: 'Pendiente',
            detalles: detallesRequest
        };

        try {
            const response = await fetch('/api/ventas', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'Authorization': 'Bearer ' + token,
                    'Idempotency-Key': idempotencyKey
                },
                body: JSON.stringify(ventaPayload)
            });

            if (response.status === 409) {
                // La venta ya fue registrada por un intento concurrente/previo con
                // la misma clave. No se duplica: se informa y se refresca.
                resetearClaveIdempotencia();
                alert('Tu compra ya fue registrada. Revisá tu historial de compras.');
                await cargarProductos();
                return;
            }

            if (!response.ok) {
                const errData = await response.json().catch(() => ({}));
                throw new Error(errData.message || errData.error || 'Error al procesar la venta en el servidor.');
            }

            const ventaCreada = await response.json();

            if (esPagoOnline) {
                // El carrito solo se limpia si el checkout inicia correctamente.
                // Ante fallo/timeout de la pasarela se conserva para reintentar.
                await iniciarCheckoutMercadoPago(ventaCreada.idVenta, token);
                vaciarCarrito();
                resetearClaveIdempotencia();
                return;
            }

            // Vaciado inmediato y limpio del carrito tras crear la venta offline.
            vaciarCarrito();
            resetearClaveIdempotencia();

            // EFECTIVO y TRANSFERENCIA conservan el flujo offline: la venta queda
            // Pendiente y el Admin/Empleado la confirma manualmente.
            const total = ventaCreada.total
                ? ventaCreada.total.toLocaleString('es-ES', { minimumFractionDigits: 2 })
                : '0.00';
            mostrarConfirmacionCompra({
                idVenta: ventaCreada.idVenta,
                estado: ventaCreada.estado || 'Pendiente',
                venta: ventaCreada,
                mensaje: `Compra registrada con éxito.\n\nTotal: $${total}\n\nEl pago se confirma al retirar o transferir.`
            });

            // Refresca el catálogo tras la venta para reflejar el stock reservado
            // sin necesidad de recargar la página (Ctrl+F5).
            await cargarProductos();
        } catch (err) {
            console.error(err);
            alert('Error al finalizar compra: ' + err.message);
        }
    } finally {
        procesarCompraConMetodo.enCurso = false;
        if (botonesCompra && typeof botonesCompra.forEach === 'function') {
            botonesCompra.forEach(btn => { btn.disabled = false; });
        }
    }
}

async function consultarEstadoMercadoPago(token) {
    try {
        const res = await fetch('/api/pagos/estado', {
            headers: { 'Authorization': 'Bearer ' + token }
        });
        if (!res.ok) {
            return { configurado: false, simulacion: false };
        }
        const data = await res.json();
        return {
            configurado: data.configurado === true,
            simulacion: data.simulacion === true
        };
    } catch (error) {
        console.error('No se pudo consultar el estado de Mercado Pago:', error);
        return { configurado: false, simulacion: false };
    }
}

async function iniciarCheckoutMercadoPago(idVenta, token) {
    const response = await fetch('/api/pagos/crear-preferencia', {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
            'Authorization': 'Bearer ' + token
        },
        body: JSON.stringify({ idVenta: idVenta })
    });

    if (!response.ok) {
        const errData = await response.json().catch(() => ({}));
        throw new Error(errData.error || errData.message || 'No se pudo iniciar el checkout de Mercado Pago.');
    }

    const preferencia = await response.json();
    const checkoutUrl = preferencia.initPoint || preferencia.sandboxInitPoint;
    if (!checkoutUrl) {
        throw new Error('Mercado Pago no devolvió una URL de checkout válida.');
    }

    // Venta creada y preferencia lista: se limpia el carrito del usuario antes
    // de salir al checkout seguro. Si algo falló antes, el carrito queda intacto.
    vaciarCarrito();
    // La confirmación definitiva llega por webhook firmado; nunca desde el navegador.
    window.location.assign(checkoutUrl);
}

async function procesarRetornoPagoMercadoPago() {
    const params = new URLSearchParams(window.location.search);
    if (params.get('pago') !== 'mercadopago') {
        return;
    }

    const idVenta = params.get('venta');
    const resultado = (params.get('estado') || 'pending').toLowerCase();
    const token = sessionStorage.getItem('sintaxis_token');
    let estadoVenta = 'Pendiente';
    let ventaMercadoPago = null;

    if (token && idVenta) {
        try {
            const res = await fetch('/api/ventas/mis-ventas', {
                headers: { 'Authorization': 'Bearer ' + token }
            });
            if (res.ok) {
                const ventas = await res.json();
                ventaMercadoPago = Array.isArray(ventas)
                    ? ventas.find(v => String(v.idVenta) === String(idVenta))
                    : null;
                if (ventaMercadoPago?.estado) {
                    estadoVenta = ventaMercadoPago.estado;
                }
            }
        } catch (error) {
            console.warn('No se pudo consultar el estado de la venta:', error);
        }
    }

    let mensaje;
    if (resultado === 'failure') {
        mensaje = '⚠️ El pago no pudo completarse. La venta quedó pendiente y no se cobró nada.';
    } else if (estadoVenta === 'Pagada' || estadoVenta === 'Entregada') {
        mensaje = `✅ ¡Pago confirmado por Mercado Pago!\n\nVenta #${idVenta || 'N/A'} acreditada correctamente.`;
    } else {
        mensaje = `⏳ Estamos confirmando tu pago con Mercado Pago.\n\nVenta #${idVenta || 'N/A'}. El estado se actualizará automáticamente cuando Mercado Pago lo confirme.`;
    }

    window.history.replaceState({}, document.title, window.location.pathname);
    setTimeout(() => mostrarConfirmacionCompra({
        idVenta: idVenta,
        estado: estadoVenta,
        venta: ventaMercadoPago,
        mensaje: mensaje
    }), 250);
}

function mostrarConfirmacionCompra({ idVenta = null, estado = 'Pendiente', mensaje = '', venta = null } = {}) {
    const existente = document.getElementById('purchaseConfirmationModal');
    if (existente) {
        existente.remove();
    }

    const estadoNormalizado = String(estado).toLowerCase();
    const esPagada = estadoNormalizado === 'pagada' || estadoNormalizado === 'entregada';
    const esRechazada = estadoNormalizado === 'rechazada'
        || estadoNormalizado === 'cancelada'
        || estadoNormalizado === 'reembolsada'
        || estadoNormalizado === 'contracargo';

    let icono = '🧾';
    let titulo = 'Pedido registrado';
    if (esPagada) {
        icono = '✅';
        titulo = '¡Pago confirmado!';
    } else if (esRechazada) {
        icono = '⚠️';
        titulo = 'Pago no completado';
    }

    const modal = document.createElement('div');
    modal.id = 'purchaseConfirmationModal';
    modal.className = 'purchase-confirmation-backdrop';
    modal.innerHTML = `
        <div class="purchase-confirmation-card" role="dialog" aria-modal="true" aria-labelledby="purchaseConfirmationTitle">
            <div class="purchase-confirmation-icon">${icono}</div>
            <h3 class="purchase-confirmation-title" id="purchaseConfirmationTitle">${titulo}</h3>
            <div class="purchase-confirmation-sale" id="purchaseConfirmationSale"></div>
            <p class="purchase-confirmation-message" id="purchaseConfirmationMessage"></p>
            <div class="purchase-confirmation-items" id="purchaseConfirmationItems"></div>
            <div class="purchase-confirmation-actions">
                <button type="button" class="btn btn-primary" id="purchaseConfirmationProfile">👤 Ver mi pedido (Mi Perfil)</button>
                <button type="button" class="btn btn-secondary" id="purchaseConfirmationContinue">🛍️ Seguir comprando</button>
                <button type="button" class="btn btn-secondary btn-session" id="purchaseConfirmationLogout" style="background: var(--accent-magenta-soft); color: var(--accent-magenta); border-color: var(--accent-magenta-line);">🚪 Cerrar sesión</button>
            </div>
        </div>
    `;

    document.body.appendChild(modal);
    document.body.style.overflow = 'hidden';

    const saleEl = modal.querySelector('#purchaseConfirmationSale');
    const messageEl = modal.querySelector('#purchaseConfirmationMessage');
    const itemsEl = modal.querySelector('#purchaseConfirmationItems');
    saleEl.textContent = idVenta ? `Venta #${idVenta} · ${estado}` : estado;
    messageEl.textContent = mensaje;
    if (itemsEl) {
        if (venta && Array.isArray(venta.detalles) && venta.detalles.length > 0) {
            itemsEl.innerHTML = generarResumenDetallesVentaHtml(venta);
            itemsEl.style.display = 'block';
        } else {
            itemsEl.style.display = 'none';
        }
    }

    const cerrar = () => {
        modal.remove();
        document.body.style.overflow = '';
    };

    modal.querySelector('#purchaseConfirmationProfile').addEventListener('click', () => {
        cerrar();
        // En retornos de Mercado Pago la landing sigue visible y tiene z-index
        // superior al perfil; hay que ocultarla para que Mi Perfil quede al frente.
        mostrarLandingPage(false);
        void abrirModalMiPerfil();
    });

    modal.querySelector('#purchaseConfirmationContinue').addEventListener('click', () => {
        cerrar();
        mostrarLandingPage(false);
        window.scrollTo({ top: 0, behavior: 'smooth' });
    });

    modal.querySelector('#purchaseConfirmationLogout').addEventListener('click', () => {
        cerrar();
        void cerrarSesion();
    });
}

// --- Autenticación y Control de Sesión ---
/**
 * Restaura el estado de autenticación persistido en sessionStorage antes de
 * decidir si corresponde mostrar el modal de login. El carrito no se toca.
 */
function restaurarEstadoAuthAlCargar() {
    const token = (sessionStorage.getItem('sintaxis_token') || '').trim();
    if (token) {
        if (!sesionPersistidaVigente()) {
            // Sesión vencida, sin timestamp de expiración o inválida: nunca se
            // restaura el último cliente; se limpia auth y carrito antes de pintar.
            vaciarCarrito();
            limpiarCarritoDeIdentidadEnSesion();
            limpiarAuthLocalStorage();
            const adminModal = document.getElementById('adminModal');
            if (adminModal) adminModal.style.display = 'none';
            const perfilModal = document.getElementById('miPerfilModal');
            if (perfilModal) perfilModal.style.display = 'none';
        } else {
            const rolGuardado = sessionStorage.getItem('sintaxis_rol');
            const rolNormalizado = normalizarRol(rolGuardado);
            if (rolNormalizado && rolNormalizado !== rolGuardado) {
                sessionStorage.setItem('sintaxis_rol', rolNormalizado);
            }
            const loginModal = document.getElementById('loginModal');
            if (loginModal) loginModal.style.display = 'none';
            const registerModal = document.getElementById('registerModal');
            if (registerModal) registerModal.style.display = 'none';
        }
    } else if (tieneClavesAuthSinToken()) {
        // Identidad sin credencial: estado huérfano. Se limpia auth y carrito
        // asociado para no renderizar un usuario autenticado sin token válido.
        limpiarCarritoDeIdentidadEnSesion();
        carrito = [];
        actualizarContadorCarrito();
        renderizarCarrito();
        limpiarAuthLocalStorage();
    }
    actualizarUIAuth();
}

/**
 * Refleja la sesión restaurada en los CTA de la landing para evitar mostrar
 * "Iniciar sesión" / "Crear cuenta" a un usuario ya autenticado tras recargar.
 */
function actualizarUILandingSesion() {
    if (typeof document === 'undefined' || typeof document.querySelectorAll !== 'function') return;
    const haySesion = Boolean(sessionStorage.getItem('sintaxis_token'));

    let ctas = document.querySelectorAll('[data-landing-auth-cta]');
    if (!ctas || ctas.length === 0) {
        const iniciales = document.querySelectorAll('button[data-action="landing-login"], button[data-action="landing-registro"]');
        iniciales.forEach(btn => {
            if (!btn.dataset) return;
            btn.dataset.landingAuthCta = btn.dataset.action === 'landing-login' ? 'login' : 'registro';
            btn.dataset.landingOriginalAction = btn.dataset.action;
            btn.dataset.landingOriginalLabel = (btn.textContent || '').trim();
        });
        ctas = document.querySelectorAll('[data-landing-auth-cta]');
    }

    ctas.forEach(btn => {
        if (!btn.dataset) return;
        const tipo = btn.dataset.landingAuthCta;
        if (haySesion) {
            btn.dataset.action = tipo === 'login' ? 'abrir-perfil' : 'landing-catalogo';
            btn.textContent = tipo === 'login' ? '👤 Mi Perfil' : '🛍️ Ver catálogo';
        } else {
            btn.dataset.action = btn.dataset.landingOriginalAction;
            btn.textContent = btn.dataset.landingOriginalLabel;
        }
    });
}

function actualizarUIAuth() {
    const container = document.getElementById('auth-action-container');
    const syncContainer = document.getElementById('sync-action-container');
    const token = sessionStorage.getItem('sintaxis_token');
    const rol = sessionStorage.getItem('sintaxis_rol');

    actualizarUILandingSesion();

    if (syncContainer) {
        if (token && (rol === 'ROLE_ADMIN' || rol === 'ROLE_EMPLEADO')) {
            syncContainer.style.display = 'flex';
            syncContainer.innerHTML = `
                <button type="button" class="btn btn-secondary" data-action="actualizar-catalogo">
                    ⚡ Actualizar catálogo
                </button>
            `;
        } else {
            syncContainer.style.display = 'none';
            syncContainer.innerHTML = '';
        }
    }

    if (!token) {
        container.innerHTML = `
            <button type="button" class="btn btn-secondary" data-action="login-abrir">
                🔑 Iniciar Sesión
            </button>
        `;
    } else {
        let html = `
            <button type="button" class="btn btn-secondary btn-session" style="background: var(--accent-magenta-soft); color: var(--accent-magenta); border-color: var(--accent-magenta-line);" data-action="cerrar-sesion">
                🚪 Cerrar Sesión
            </button>
            <button type="button" class="btn btn-primary" style="background: rgba(56, 189, 248, 0.15); color: var(--accent-cyan); border-color: rgba(56,189,248,0.3);" data-action="abrir-perfil">
                👤 Mi Perfil
            </button>
        `;
        if (rol === 'ROLE_ADMIN' || rol === 'ROLE_EMPLEADO') {
            html += `
                <button type="button" class="btn btn-primary" style="background: rgba(16, 185, 129, 0.15); color: var(--success-emerald); border-color: rgba(16, 185, 129, 0.3);" data-action="abrir-panel-admin">
                    ⚙️ Panel Admin
                </button>
            `;
        }
        container.innerHTML = html;
    }
}

function toggleLoginModal(abrir, mantenerAccionPendiente = false) {
    const modal = document.getElementById('loginModal');
    const errorMsg = document.getElementById('loginErrorMsg');
    errorMsg.style.display = 'none';
    errorMsg.textContent = '';
    if (abrir) {
        // Con una sesión persistida no se debe pedir login nuevamente al recargar.
        if (sessionStorage.getItem('sintaxis_token')) {
            modal.style.display = 'none';
            actualizarUIAuth();
            return;
        }
        modal.style.display = 'flex';
        document.getElementById('loginEmail').focus();
    } else {
        modal.style.display = 'none';
        document.getElementById('loginForm').reset();
        if (!mantenerAccionPendiente) {
            cancelarAccionPendiente();
        }
    }
}

async function ejecutarLogin(event) {
    event.preventDefault();
    const email = document.getElementById('loginEmail').value.trim();
    const password = document.getElementById('loginPassword').value;
    const errorMsg = document.getElementById('loginErrorMsg');

    errorMsg.style.display = 'none';

    try {
        const response = await fetch('/api/auth/login', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({ email, password })
        });

        if (!response.ok) {
            const errData = await response.json().catch(() => ({}));
            throw new Error(errData.message || 'Credenciales inválidas o error en el servidor.');
        }

        const data = await response.json();
        
        let rolGuardar = data.rol;
        if (rolGuardar && !rolGuardar.startsWith('ROLE_')) {
            rolGuardar = 'ROLE_' + rolGuardar;
        }

        sessionStorage.setItem('sintaxis_token', data.token);
        sessionStorage.setItem('sintaxis_rol', rolGuardar);
        sessionStorage.setItem('sintaxis_email', data.email);
        if (data.idCliente) {
            sessionStorage.setItem('sintaxis_idCliente', data.idCliente);
        } else {
            sessionStorage.removeItem('sintaxis_idCliente');
        }
        sessionStorage.setItem('sintaxis_esVip', data.esVip === true ? 'true' : 'false');
        if (data.puntosAcumulados !== undefined && data.puntosAcumulados !== null) {
            sessionStorage.setItem('sintaxis_puntos', String(data.puntosAcumulados));
        }

        iniciarTemporizadorInactividad();
        activarCarritoDeUsuarioActual();
        toggleLoginModal(false, true);
        actualizarUIAuth();
        const esStaff = rolGuardar === 'ROLE_ADMIN' || rolGuardar === 'ROLE_EMPLEADO';
        if (esStaff && typeof cargarProductos === 'function') {
            // Recarga con Authorization para obtener el DTO de backoffice
            // (stockMinimo/activo) y habilitar el panel sin falsos críticos.
            await cargarProductos();
        }
        mostrarToast(`¡Bienvenido de nuevo, ${data.email}!`, 'success');
        void sincronizarEstadoVipCliente();
        reanudarAccionPendiente();
    } catch (err) {
        console.error(err);
        errorMsg.textContent = err.message || 'Error al iniciar sesión.';
        errorMsg.style.display = 'block';
    }
}

async function cerrarSesion() {
    const token = sessionStorage.getItem('sintaxis_token');
    try {
        if (token) {
            await fetch('/api/auth/logout', {
                method: 'POST',
                headers: {
                    'Authorization': 'Bearer ' + token
                }
            });
        }
    } catch (e) {
        console.error('Error al notificar logout al servidor', e);
    } finally {
        vaciarCarrito();
        limpiarAuthLocalStorage();
        cancelarAccionPendiente();
        window.ventasClienteCache = {};
        detenerTemporizadorInactividad();
        actualizarUIAuth();
        if (typeof cargarProductos === 'function') {
            // Sin token el catálogo vuelve a la proyección pública (sin campos
            // internos de backoffice) y se limpian los datos del staff.
            await cargarProductos();
        }
        alert('Sesión cerrada correctamente.');
    }
}

function irPanelAdmin() {
    void toggleAdminModal(true);
}

// --- Gestión de Perfil de Cliente y Cambio de Contraseña ---
function toggleMiPerfilModal(abrir) {
    const modal = document.getElementById('miPerfilModal');
    if (modal) {
        modal.style.display = abrir ? 'flex' : 'none';
    }
}

async function abrirModalMiPerfil() {
    console.log('abrirModalMiPerfil ejecutado - cargando perfil de cliente e historial de ventas');
    toggleMiPerfilModal(true);
    const container = document.getElementById('miPerfilContainer');
    const token = sessionStorage.getItem('sintaxis_token');
    const rol = sessionStorage.getItem('sintaxis_rol');

    if (!token) {
        mostrarToast('Debes iniciar sesión para ver tu perfil.', 'error');
        toggleLoginModal(true);
        return;
    }

    // Garantiza que Mi Perfil no quede detrás de la landing (z-index 5000),
    // especialmente al volver del checkout de Mercado Pago.
    mostrarLandingPage(false);
    container.innerHTML = `<div style="text-align: center; color: var(--text-secondary); padding: 2rem;">Cargando perfil e historial...</div>`;

    try {
        let data = {};
        let esAdminOEmpleado = rol === 'ROLE_ADMIN' || rol === 'ROLE_EMPLEADO';

        if (esAdminOEmpleado) {
            const respPerfil = await fetch('/api/auth/perfil', {
                headers: { 'Authorization': 'Bearer ' + token }
            });
            if (!respPerfil.ok) throw new Error('No se pudo cargar el perfil de usuario.');
            const userPerfil = await respPerfil.json();
            
            data = {
                nombre: userPerfil.nombre || 'Administrador',
                apellido: '',
                email: userPerfil.email,
                telefono: userPerfil.telefono || 'No requerido',
                direccion: userPerfil.direccion || 'No requerida',
                esVip: false,
                puntosAcumulados: 0,
                historialCompras: []
            };
        } else {
            const response = await fetch('/api/clientes/mi-perfil', {
                headers: { 'Authorization': 'Bearer ' + token }
            });
            if (!response.ok) throw new Error('No se pudo cargar la información del perfil.');
            data = await response.json();
        }

        if (!esAdminOEmpleado) {
            sessionStorage.setItem('sintaxis_esVip', (data.esVip || data.es_vip) ? 'true' : 'false');
            sessionStorage.setItem('sintaxis_puntos', String(data.puntosAcumulados || 0));
            if (data.puntosParaVip !== undefined && data.puntosParaVip !== null) {
                sessionStorage.setItem('sintaxis_puntosParaVip', String(data.puntosParaVip));
            }
        }

        const progresoVip = calcularProgresoVip(
            data.puntosAcumulados || 0,
            data.puntosParaVip || Number(sessionStorage.getItem('sintaxis_puntosParaVip') || 100)
        );
        const esVipActual = Boolean(data.esVip || data.es_vip);
        const vipTitulo = esVipActual ? '👑 Nivel VIP alcanzado' : '⭐ Camino al nivel VIP';
        const vipMensaje = (esVipActual || progresoVip.alcanzado)
            ? 'Disfrutás de un 10% de descuento VIP en cada compra. ¡Gracias por tu fidelidad!'
            : `Te faltan ${progresoVip.faltan} puntos para desbloquear el 10% de descuento VIP.`;
        const progresoVipHtml = !esAdminOEmpleado ? `
            <div class="vip-progress-card">
                <div class="vip-progress-head">
                    <strong>${vipTitulo}</strong>
                    <span>${progresoVip.puntos} / ${progresoVip.objetivo} puntos</span>
                </div>
                <div class="vip-progress-track" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${progresoVip.porcentaje}" aria-label="Progreso hacia el nivel VIP">
                    <div class="vip-progress-fill" style="width: ${progresoVip.porcentaje}%;"></div>
                </div>
                <div class="vip-progress-caption">
                    ${vipMensaje}
                </div>
            </div>
        ` : '';

        window.ventasClienteCache = {};
        if (data.historialCompras && Array.isArray(data.historialCompras)) {
            data.historialCompras.forEach(v => {
                if (v?.idVenta !== undefined) {
                    window.ventasClienteCache[String(v.idVenta)] = v;
                }
            });
        }

        let historialHtml = '';
        if (!data.historialCompras || data.historialCompras.length === 0) {
            historialHtml = `<div class="empty-state" style="padding: 1.75rem 1rem; font-size: 0.85rem;">
                <div style="font-size: 2rem; margin-bottom: 0.4rem;">🛍️</div>
                <strong style="display: block; color: var(--text-main); margin-bottom: 0.3rem;">Todavía no realizaste compras</strong>
                <p style="margin-bottom: 1rem;">Tu primer pedido aparecerá acá con su comprobante descargable.</p>
                <button type="button" class="btn btn-primary" data-action="explorar-catalogo">Explorar catálogo</button>
            </div>`;
        } else {
            historialHtml = `<div style="display: flex; flex-direction: column; gap: 0.75rem; max-height: 250px; overflow-y: auto; padding-right: 0.25rem;">`;
            data.historialCompras.forEach(v => {
                const fechaF = v.fecha ? new Date(v.fecha).toLocaleString() : 'Fecha no disp.';
                let estadoCol = 'color: var(--danger-rose); background: rgba(244,63,94,0.1); border-color: rgba(244,63,94,0.3);';
                if (v.estado === 'Pagada') {
                    estadoCol = 'color: var(--success-emerald); background: rgba(16,185,129,0.1); border-color: rgba(16,185,129,0.3);';
                } else if (v.estado === 'Pendiente') {
                    estadoCol = 'color: #f59e0b; background: rgba(245,158,11,0.1); border-color: rgba(245,158,11,0.3);';
                }
                let detalleOrdenHtml = '';
                if (v.detalles && v.detalles.length > 0) {
                    const etiquetaDetalle = v.detalles.length === 1 ? 'producto' : 'productos';
                    detalleOrdenHtml = `<details class="order-details">
                           <summary>Ver detalle (${v.detalles.length} ${etiquetaDetalle})</summary>
                           ${generarResumenDetallesVentaHtml(v)}
                       </details>`;
                }
                historialHtml += `
                    <div style="background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 0.75rem 1rem;">
                        <div style="display: flex; justify-content: space-between; align-items: center; gap: 1rem; flex-wrap: wrap;">
                            <div>
                                <div style="font-size: 0.75rem; font-family: 'JetBrains Mono', monospace; color: var(--text-secondary);">PEDIDO #${v.idVenta} — ${escapeHtml(fechaF)}</div>
                                <div style="font-size: 0.85rem; font-weight: 600; color: var(--text-main); margin-top: 0.1rem;">${formatearMetodoPago(v.metodoPago, v.idVenta)}</div>
                            </div>
                            <div style="display: flex; align-items: center; gap: 0.75rem; flex-wrap: wrap;">
                                <span style="font-size: 0.7rem; padding: 0.15rem 0.5rem; border-radius: 4px; border: 1px solid; font-weight: 600; ${estadoCol}">${v.estado}</span>
                                <span style="font-size: 0.95rem; font-weight: 700; font-family: 'JetBrains Mono', monospace; color: var(--accent-cyan);">$${Number(v.total || 0).toFixed(2)}</span>
                                <button type="button" class="btn btn-secondary receipt-history-btn" style="padding: 0.25rem 0.6rem; font-size: 0.72rem;" data-action="abrir-recibo" data-venta-id="${v.idVenta}">🧾 Recibo</button>
                            </div>
                        </div>
                        ${detalleOrdenHtml}
                    </div>
                `;
            });
            historialHtml += `</div>`;
        }

        const esVipBadge = data.es_vip || data.esVip;
        const vipBadgeFondo = esVipBadge ? 'rgba(16,185,129,0.2)' : 'rgba(100,116,139,0.2)';
        const vipBadgeColor = esVipBadge ? 'var(--success-emerald)' : 'var(--text-secondary)';
        const vipBadgeBorde = esVipBadge ? 'rgba(16,185,129,0.4)' : 'rgba(100,116,139,0.3)';
        const vipBadgeTexto = esVipBadge ? '👑 VIP MEMBER' : '👤 Cliente Standard';
        const historialComprasCount = data.historialCompras ? data.historialCompras.length : 0;

        container.innerHTML = `
            <div style="display: flex; flex-direction: column; gap: 1.5rem;">
                <!-- Tarjeta de Datos y Puntos -->
                <div style="background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 1.25rem;">
                    <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 1rem; flex-wrap: wrap; gap: 0.5rem;">
                        <h4 style="font-size: 0.95rem; font-weight: 600; color: var(--text-main); display: flex; align-items: center; gap: 0.4rem;">
                            📋 Datos Personales & Fidelización
                        </h4>
                        <div style="display: flex; gap: 0.5rem; align-items: center;">
                            ${!esAdminOEmpleado ? `
                                <span style="font-size: 0.75rem; background: rgba(56,189,248,0.15); color: var(--accent-cyan); border: 1px solid rgba(56,189,248,0.3); padding: 0.2rem 0.6rem; border-radius: 20px; font-weight: 600;">
                                    🌟 Puntos: ${data.puntosAcumulados || 0}
                                </span>
                                <span style="font-size: 0.75rem; background: ${vipBadgeFondo}; color: ${vipBadgeColor}; border: 1px solid ${vipBadgeBorde}; padding: 0.2rem 0.6rem; border-radius: 20px; font-weight: 600;">
                                    ${vipBadgeTexto}
                                </span>
                            ` : `
                                <span style="font-size: 0.75rem; background: rgba(16, 185, 129, 0.15); color: var(--success-emerald); border: 1px solid rgba(16, 185, 129, 0.3); padding: 0.2rem 0.6rem; border-radius: 20px; font-weight: 600;">
                                    🛡️ Rol: ${rol.replace('ROLE_', '')}
                                </span>
                            `}
                        </div>
                    </div>
                    <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 0.75rem; font-size: 0.85rem;">
                        <div><span style="color: var(--text-secondary);">Nombre:</span> <strong style="color: var(--text-main);">${data.nombre || ''} ${data.apellido || ''}</strong></div>
                        <div><span style="color: var(--text-secondary);">Email:</span> <strong style="color: var(--text-main);">${data.email || ''}</strong></div>
                        ${!esAdminOEmpleado ? `
                            <div><span style="color: var(--text-secondary);">Teléfono:</span> <strong style="color: var(--text-main);">${data.telefono || 'No registrado'}</strong></div>
                            <div><span style="color: var(--text-secondary);">Dirección:</span> <strong style="color: var(--text-main);">${data.direccion || 'No registrada'}</strong></div>
                        ` : ''}
                    </div>
                    ${progresoVipHtml}
                </div>

                <!-- Historial de Compras (Solo para Clientes) -->
                ${!esAdminOEmpleado ? `
                    <div>
                        <h4 style="font-size: 0.95rem; font-weight: 600; color: var(--text-main); margin-bottom: 0.75rem; display: flex; align-items: center; gap: 0.4rem;">
                            🛍️ Historial de Compras (${historialComprasCount})
                        </h4>
                        ${historialHtml}
                    </div>
                ` : ''}

                <!-- Sección Cambio de Contraseña -->
                <div style="background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 1.25rem;">
                    <h4 style="font-size: 0.95rem; font-weight: 600; color: var(--text-main); margin-bottom: 0.75rem; display: flex; align-items: center; gap: 0.4rem;">
                        🔐 Seguridad & Cambio de Contraseña
                    </h4>
                    <form id="cambiarPasswordForm" data-submit-action="cambiar-password" style="display: flex; flex-direction: column; gap: 0.75rem;">
                        <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 0.75rem;">
                            <div>
                                <label style="display: block; font-size: 0.75rem; font-weight: 600; text-transform: uppercase; color: var(--text-secondary); margin-bottom: 0.3rem;">Contraseña Actual *</label>
                                <input type="password" id="passActual" required autocomplete="current-password" placeholder="••••••••" style="width: 100%; background: var(--surface); border: 1px solid var(--border-color); color: var(--text-main); padding: 0.5rem; border-radius: var(--radius); font-size: 0.85rem;">
                            </div>
                            <div>
                                <label style="display: block; font-size: 0.75rem; font-weight: 600; text-transform: uppercase; color: var(--text-secondary); margin-bottom: 0.3rem;">Nueva Contraseña *</label>
                                <input type="password" id="passNueva" required minlength="8" autocomplete="new-password" placeholder="Mínimo 8 caracteres, con mayúscula, minúscula y número" style="width: 100%; background: var(--surface); border: 1px solid var(--border-color); color: var(--text-main); padding: 0.5rem; border-radius: var(--radius); font-size: 0.85rem;">
                            </div>
                        </div>
                        <div id="passErrorMsg" style="color: var(--danger-rose); font-size: 0.8rem; display: none;"></div>
                        <div style="display: flex; justify-content: flex-end; margin-top: 0.25rem;">
                            <button type="submit" class="btn btn-primary" style="font-size: 0.8rem; padding: 0.4rem 1rem;">Actualizar Contraseña</button>
                        </div>
                    </form>
                </div>
            </div>
        `;

    } catch (err) {
        console.error(err);
        container.innerHTML = `<div style="text-align: center; color: var(--danger-rose); padding: 2rem;">Error al cargar tu perfil: ${err.message}</div>`;
    }
}

function validarContrasenaSegura(password) {
    if (!password || password.length < 8) return false;
    return /[A-Z]/.test(password) && /[a-z]/.test(password) && /\d/.test(password);
}

async function ejecutarCambiarPassword(event) {
    event.preventDefault();
    const passwordActual = document.getElementById('passActual').value;
    const passwordNueva = document.getElementById('passNueva').value;
    const errorMsg = document.getElementById('passErrorMsg');
    const token = sessionStorage.getItem('sintaxis_token');

    errorMsg.style.display = 'none';

    if (!validarContrasenaSegura(passwordNueva)) {
        errorMsg.textContent = 'La nueva contraseña debe tener al menos 8 caracteres e incluir mayúsculas, minúsculas y números.';
        errorMsg.style.display = 'block';
        return;
    }

    try {
        const response = await fetch('/api/auth/cambiar-password', {
            method: 'PATCH',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': 'Bearer ' + token
            },
            body: JSON.stringify({ passwordActual, passwordNueva })
        });

        if (!response.ok) {
            const errData = await response.json().catch(() => ({}));
            throw new Error(errData.message || 'La contraseña actual es incorrecta o el formato es inválido.');
        }

        mostrarToast('¡Contraseña actualizada con éxito!', 'success');
        document.getElementById('cambiarPasswordForm').reset();
    } catch (err) {
        console.error(err);
        errorMsg.textContent = err.message || 'Error al cambiar la contraseña.';
        errorMsg.style.display = 'block';
    }
}

// --- Historial de Compras del Cliente ---
function toggleMisComprasModal(abrir) {
    const modal = document.getElementById('misComprasModal');
    if (modal) {
        modal.style.display = abrir ? 'flex' : 'none';
    }
}

async function abrirModalMisCompras() {
    toggleMisComprasModal(true);
    const container = document.getElementById('misComprasContainer');
    const token = sessionStorage.getItem('sintaxis_token');

    if (!token) {
        mostrarToast('Debes iniciar sesión para ver tu historial de compras.', 'error');
        toggleLoginModal(true);
        return;
    }

    container.innerHTML = `<div style="text-align: center; color: var(--text-secondary); padding: 2rem;">Cargando tus compras...</div>`;

    try {
        const response = await fetch('/api/ventas/mis-ventas', {
            headers: {
                'Authorization': 'Bearer ' + token
            }
        });

        if (!response.ok) {
            throw new Error('No se pudo cargar el historial de compras.');
        }

        const ventas = await response.json();

        window.ventasClienteCache = {};
        if (Array.isArray(ventas)) {
            ventas.forEach(v => {
                if (v?.idVenta !== undefined) {
                    window.ventasClienteCache[String(v.idVenta)] = v;
                }
            });
        }

        if (!ventas || ventas.length === 0) {
            container.innerHTML = `
                <div style="text-align: center; padding: 3rem; color: var(--text-secondary);">
                    <div style="font-size: 2.5rem; margin-bottom: 0.75rem;">🛍️</div>
                    <div style="font-size: 1rem; font-weight: 600; color: var(--text-main); margin-bottom: 0.25rem;">Aún no tienes compras realizadas</div>
                    <p style="font-size: 0.85rem; margin-bottom: 1.5rem;">Explora nuestros celulares y accesorios para realizar tu primer pedido.</p>
                    <button type="button" class="btn btn-primary" data-action="explorar-catalogo">Ir a Ver Catálogo</button>
                </div>
            `;
            return;
        }

        let html = `<div style="display: flex; flex-direction: column; gap: 1rem;">`;
        ventas.forEach(v => {
            const fechaFormateada = v.fecha ? new Date(v.fecha).toLocaleString() : 'Fecha no disponible';
            let estadoColor = 'color: var(--danger-rose); background: rgba(244,63,94,0.1); border-color: rgba(244,63,94,0.3);';
            if (v.estado === 'Pagada') {
                estadoColor = 'color: var(--success-emerald); background: rgba(16,185,129,0.1); border-color: rgba(16,185,129,0.3);';
            } else if (v.estado === 'Pendiente') {
                estadoColor = 'color: #f59e0b; background: rgba(245,158,11,0.1); border-color: rgba(245,158,11,0.3);';
            } else if (v.estado === 'Entregada') {
                estadoColor = 'color: var(--accent-cyan); background: rgba(56,189,248,0.1); border-color: rgba(56,189,248,0.3);';
            }

            let detallesHtml = '';
            if (v.detalles && v.detalles.length > 0) {
                detallesHtml = `
                    <div style="margin-top: 0.75rem; border-top: 1px solid var(--border-color); padding-top: 0.75rem;">
                        <div style="font-size: 0.75rem; font-weight: 600; text-transform: uppercase; color: var(--text-secondary); margin-bottom: 0.5rem;">Productos en esta orden:</div>
                        <div style="display: flex; flex-direction: column; gap: 0.4rem;">
                `;
                v.detalles.forEach(d => {
                    const subtotalItem = (d.subtotalDetalle !== undefined && d.subtotalDetalle !== null) ? d.subtotalDetalle : (d.cantidad * (d.precioUnitario || 0));
                    const nombreItem = d.productoNombre || d.nombreProducto || ('Producto #' + d.idProducto);
                    detallesHtml += `
                        <div style="display: flex; justify-content: space-between; gap: 0.75rem; font-size: 0.825rem; background: var(--bg-canvas); padding: 0.4rem 0.75rem; border-radius: var(--radius); border: 1px solid var(--border-color);">
                            <span><strong>${d.cantidad}x</strong> ${escapeHtml(nombreItem)} <span style="color: var(--text-muted);">· $${Number(d.precioUnitario || 0).toFixed(2)} c/u</span></span>
                            <span style="font-family: 'JetBrains Mono', monospace; color: var(--accent-cyan);">$${Number(subtotalItem).toFixed(2)}</span>
                        </div>
                    `;
                });
                detallesHtml += `</div></div>`;
            }

            html += `
                <div style="background: var(--surface); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 1.25rem; box-shadow: var(--shadow-kyu);">
                    <div style="display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap;">
                        <div>
                            <div style="font-size: 0.75rem; font-family: 'JetBrains Mono', monospace; color: var(--text-secondary);">PEDIDO #${v.idVenta}</div>
                            <div style="font-size: 0.85rem; color: var(--text-secondary); margin-top: 0.2rem;">📅 ${fechaFormateada}</div>
                            <div style="font-size: 0.85rem; margin-top: 0.3rem;">Método: <strong>${formatearMetodoPago(v.metodoPago, v.idVenta)}</strong></div>
                        </div>
                        <div style="display: flex; flex-direction: column; align-items: flex-end; gap: 0.4rem;">
                            <span style="font-size: 0.75rem; padding: 0.2rem 0.6rem; border-radius: 4px; border: 1px solid; font-weight: 600; ${estadoColor}">${v.estado}</span>
                            <div style="font-size: 1.1rem; font-weight: 700; font-family: 'JetBrains Mono', monospace; color: var(--accent-cyan);">$${Number(v.total || 0).toFixed(2)}</div>
                            <button type="button" class="btn btn-secondary receipt-history-btn" style="padding: 0.3rem 0.7rem; font-size: 0.75rem;" data-action="abrir-recibo" data-venta-id="${v.idVenta}">🧾 Ver recibo</button>
                        </div>
                    </div>
                    ${detallesHtml}
                </div>
            `;
        });
        html += `</div>`;
        container.innerHTML = html;

    } catch (err) {
        console.error(err);
        container.innerHTML = `<div style="text-align: center; color: var(--danger-rose); padding: 2rem;">Error al cargar tus compras: ${err.message}</div>`;
    }
}

// --- Recibo / Factura del Cliente ---
let reciboVentaActual = null;

function formatearFechaRecibo(fecha) {
    if (!fecha) return 'Fecha no disponible';
    const valor = new Date(fecha);
    if (Number.isNaN(valor.getTime())) return String(fecha);
    return valor.toLocaleString('es-AR', { dateStyle: 'long', timeStyle: 'short' });
}

/**
 * Calcula los totales de una venta a partir de los detalles persistidos.
 * Se usa para confirmaciones, perfil, panel admin y recibos.
 */
function calcularTotalesVenta(venta) {
    const detalles = Array.isArray(venta?.detalles) ? venta.detalles : [];
    const subtotalCalculado = detalles.reduce((sum, d) => {
        const valor = (d.subtotalDetalle !== undefined && d.subtotalDetalle !== null)
            ? d.subtotalDetalle
            : (Number(d.cantidad) || 0) * (Number(d.precioUnitario) || 0);
        return sum + (Number(valor) || 0);
    }, 0);
    const subtotal = Number(venta?.subtotal !== undefined && venta.subtotal !== null
        ? venta.subtotal
        : subtotalCalculado);
    const descuento = Number(venta?.descuento ? venta.descuento : 0);
    const total = Number(venta?.total !== undefined && venta.total !== null
        ? venta.total
        : Math.max(0, subtotal - descuento));
    return { detalles, subtotal, descuento, total };
}

/**
 * Tabla HTML reutilizable con el detalle itemizado de una venta.
 */
function generarResumenDetallesVentaHtml(venta) {
    const { detalles, subtotal, descuento, total } = calcularTotalesVenta(venta);
    const filas = detalles.length > 0
        ? detalles.map(d => {
            const cantidad = Number(d.cantidad) || 0;
            const precio = Number(d.precioUnitario) || 0;
            const subtotalDetalle = (d.subtotalDetalle !== undefined && d.subtotalDetalle !== null)
                ? Number(d.subtotalDetalle)
                : cantidad * precio;
            const nombre = d.productoNombre || d.nombreProducto || ('Producto #' + (d.idProducto || ''));
            return `<tr>
                <td>${escapeHtml(nombre)}</td>
                <td style="text-align:center;">${cantidad}</td>
                <td style="text-align:right;">${formatearMoneda(precio)}</td>
                <td style="text-align:right;">${formatearMoneda(subtotalDetalle)}</td>
            </tr>`;
        }).join('')
        : '<tr><td colspan="4" style="text-align:center; color: var(--text-secondary);">Sin detalle de productos disponible.</td></tr>';

    return `
        <div class="order-items-summary">
            <table class="receipt-table">
                <thead>
                    <tr>
                        <th>Producto</th>
                        <th style="text-align:center;">Cant.</th>
                        <th style="text-align:right;">Precio Unit.</th>
                        <th style="text-align:right;">Subtotal</th>
                    </tr>
                </thead>
                <tbody>${filas}</tbody>
            </table>
            <div class="receipt-totals">
                <div class="receipt-totals-row"><span>Subtotal</span><span>${formatearMoneda(subtotal)}</span></div>
                ${descuento > 0 ? `<div class="receipt-totals-row" style="color: var(--success-emerald);"><span>👑 Descuento VIP</span><span style="color: var(--success-emerald);">-${formatearMoneda(descuento)}</span></div>` : ''}
                <div class="receipt-totals-row receipt-grand-total"><span>Total</span><span>${formatearMoneda(total)}</span></div>
            </div>
        </div>
    `;
}

function generarReciboVentaHtml(venta) {
    const v = venta || {};
    const detalles = Array.isArray(v.detalles) ? v.detalles : [];
    const subtotalCalculado = detalles.reduce((sum, d) => {
        const valor = (d.subtotalDetalle !== undefined && d.subtotalDetalle !== null)
            ? d.subtotalDetalle
            : (Number(d.cantidad) || 0) * (Number(d.precioUnitario) || 0);
        return sum + (Number(valor) || 0);
    }, 0);
    const subtotal = Number(v.subtotal !== undefined && v.subtotal !== null ? v.subtotal : subtotalCalculado);
    const descuento = Number(v.descuento || 0);
    const total = Number(v.total !== undefined && v.total !== null ? v.total : Math.max(0, subtotal - descuento));
    const cliente = [v.nombreCliente, v.apellidoCliente].filter(Boolean).join(' ')
        || sessionStorage.getItem('sintaxis_email')
        || 'Cliente Sintaxis';

    const filas = detalles.length > 0
        ? detalles.map(d => {
            const cantidad = Number(d.cantidad) || 0;
            const precio = Number(d.precioUnitario) || 0;
            const subtotalDetalle = (d.subtotalDetalle !== undefined && d.subtotalDetalle !== null)
                ? Number(d.subtotalDetalle)
                : cantidad * precio;
            return `<tr>
                <td>${escapeHtml(d.productoNombre || d.nombreProducto || ('Producto #' + (d.idProducto || '')))}</td>
                <td>${cantidad}</td>
                <td>${formatearMoneda(precio)}</td>
                <td>${formatearMoneda(subtotalDetalle)}</td>
            </tr>`;
        }).join('')
        : '<tr><td colspan="4" style="text-align:center; color:#9CA3AF;">Sin detalle de productos disponible.</td></tr>';

    const descuentoHtml = descuento > 0
        ? `<div class="receipt-totals-row" style="color:#10B981;">
                <span>👑 Descuento VIP</span>
                <span style="color:#10B981;">-${formatearMoneda(descuento)}</span>
           </div>`
        : '';

    return `
        <div class="receipt-paper">
            <div class="receipt-brand">
                <div class="receipt-brand-mark">Sint<span>axis</span></div>
                <p>Tech Store · Celulares &amp; Accesorios</p>
                <p>Comprobante de compra</p>
            </div>
            <div class="receipt-meta">
                <div><span>Comprobante:</span> <strong>#SIN-${String(v.idVenta || 'N/A').padStart(6, '0')}</strong></div>
                <div><span>Estado:</span> <strong>${escapeHtml(v.estado || 'Pendiente')}</strong></div>
                <div><span>Fecha:</span> <strong>${escapeHtml(formatearFechaRecibo(v.fecha))}</strong></div>
                <div><span>Método de pago:</span> <strong>${escapeHtml(formatearMetodoPago(v.metodoPago, v.idVenta))}</strong></div>
                <div style="grid-column: 1 / -1;"><span>Cliente:</span> <strong>${escapeHtml(cliente)}</strong></div>
                ${v.emailCliente ? `<div style="grid-column: 1 / -1;"><span>Email:</span> <strong>${escapeHtml(v.emailCliente)}</strong></div>` : ''}
            </div>
            <table class="receipt-table">
                <thead>
                    <tr>
                        <th>Producto</th>
                        <th style="text-align:center;">Cant.</th>
                        <th style="text-align:right;">Precio Unit.</th>
                        <th style="text-align:right;">Subtotal</th>
                    </tr>
                </thead>
                <tbody>${filas}</tbody>
            </table>
            <div class="receipt-totals">
                <div class="receipt-totals-row"><span>Subtotal</span><span>${formatearMoneda(subtotal)}</span></div>
                ${descuentoHtml}
                <div class="receipt-totals-row receipt-grand-total"><span>Total</span><span>${formatearMoneda(total)}</span></div>
            </div>
            <div class="receipt-footer">
                Gracias por comprar en Sintaxis Tech Store.<br>
                Este comprobante fue generado digitalmente y es válido como constancia de tu pedido.<br>
                Sintaxis · Est. 2026
            </div>
        </div>
    `;
}

function abrirReciboVenta(idVenta) {
    const venta = window.ventasClienteCache[String(idVenta)];
    const modal = document.getElementById('receiptModal');
    const content = document.getElementById('receiptModalContent');
    const title = document.getElementById('receiptModalTitle');
    if (!venta) {
        mostrarToast('No se encontró la información del comprobante.', 'error');
        return;
    }
    reciboVentaActual = venta;
    if (title) title.textContent = `🧾 Recibo Sintaxis #${idVenta}`;
    content.innerHTML = generarReciboVentaHtml(venta);
    modal.style.display = 'flex';
    document.body.style.overflow = 'hidden';
}

function cerrarReciboVenta() {
    const modal = document.getElementById('receiptModal');
    if (modal) modal.style.display = 'none';
    reciboVentaActual = null;
    document.body.style.overflow = '';
}

function generarDocumentoReciboCompleto(venta) {
    return `<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Recibo Sintaxis #${escapeHtml(String(venta?.idVenta || 'N/A'))}</title>
<style>
    :root { color-scheme: dark; }
    body { margin: 0; padding: 24px; background: #090A0F; color: #F3F4F6; font-family: Inter, Arial, sans-serif; }
    .receipt-paper { max-width: 620px; margin: 0 auto; border: 1px solid #1F2430; border-radius: 10px; padding: 28px; background: #12141C; }
    .receipt-brand { text-align: center; border-bottom: 1px dashed #1F2430; padding-bottom: 14px; margin-bottom: 16px; }
    .receipt-brand-mark { font-size: 26px; font-weight: 800; }
    .receipt-brand-mark span { color: #38BDF8; }
    .receipt-brand p { margin: 4px 0 0; font-size: 11px; letter-spacing: 1px; text-transform: uppercase; color: #9CA3AF; }
    .receipt-meta { display: grid; grid-template-columns: 1fr 1fr; gap: 6px 16px; font-size: 12px; color: #9CA3AF; margin-bottom: 16px; }
    .receipt-meta strong { color: #F3F4F6; }
    .receipt-table { width: 100%; border-collapse: collapse; font-size: 12px; margin-bottom: 16px; }
    .receipt-table th { text-align: left; padding: 8px 4px; border-bottom: 1px solid #1F2430; color: #9CA3AF; font-size: 10px; text-transform: uppercase; }
    .receipt-table td { padding: 8px 4px; border-bottom: 1px dashed #1F2430; }
    .receipt-table th:last-child, .receipt-table td:last-child { text-align: right; }
    .receipt-totals { border-top: 1px dashed #1F2430; padding-top: 12px; display: flex; flex-direction: column; gap: 6px; font-size: 13px; }
    .receipt-totals-row { display: flex; justify-content: space-between; color: #9CA3AF; }
    .receipt-totals-row span:last-child { color: #F3F4F6; font-family: 'Courier New', monospace; }
    .receipt-grand-total { font-size: 16px; font-weight: 700; color: #F3F4F6; border-top: 1px solid #1F2430; padding-top: 10px; }
    .receipt-grand-total span:last-child { color: #38BDF8; }
    .receipt-footer { margin-top: 20px; padding-top: 14px; border-top: 1px dashed #1F2430; text-align: center; font-size: 11px; color: #6B7280; line-height: 1.6; }
    @media print { body { background: #fff; color: #111; padding: 0; } .receipt-paper { border: none; background: #fff; color: #111; } .receipt-meta strong, .receipt-table td, .receipt-grand-total { color: #111; } }
</style>
</head>
<body>${generarReciboVentaHtml(venta)}</body>
</html>`;
}

function imprimirReciboVenta() {
    if (!reciboVentaActual) {
        mostrarToast('No hay un recibo abierto para imprimir.', 'error');
        return;
    }
    const ventana = window.open('', '_blank');
    if (!ventana) {
        window.print();
        return;
    }
    ventana.document.open();
    ventana.document.write(generarDocumentoReciboCompleto(reciboVentaActual));
    ventana.document.close();
    ventana.focus();
    setTimeout(() => ventana.print(), 250);
}

function descargarReciboVenta() {
    if (!reciboVentaActual) {
        mostrarToast('No hay un recibo abierto para descargar.', 'error');
        return;
    }
    const html = generarDocumentoReciboCompleto(reciboVentaActual);
    const blob = new Blob([html], { type: 'text/html;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const enlace = document.createElement('a');
    enlace.href = url;
    enlace.download = `recibo-sintaxis-${reciboVentaActual.idVenta || 'pedido'}.html`;
    document.body.appendChild(enlace);
    enlace.click();
    enlace.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    mostrarToast('Recibo descargado correctamente.', 'success');
}

function mostrarToast(mensaje, tipo = 'success') {
    const container = document.getElementById('toastContainer');
    if (!container) return;

    const toast = document.createElement('div');
    toast.className = `toast-notification ${tipo}`;

    let icono = '✨';
    if (tipo === 'success') icono = '✅';
    if (tipo === 'error') icono = '❌';
    if (tipo === 'info') icono = 'ℹ️';

    toast.innerHTML = `
        <span style="font-size: 1.1rem; flex-shrink: 0;">${icono}</span>
        <div style="flex: 1; font-weight: 500;">${mensaje}</div>
    `;

    container.appendChild(toast);

    setTimeout(() => {
        toast.classList.add('hiding');
        setTimeout(() => {
            toast.remove();
        }, 250);
    }, 3500);
}

// --- Registro Público & Gestión de Usuarios ---
function toggleRegisterModal(abrir, mantenerAccionPendiente = false) {
    const modal = document.getElementById('registerModal');
    const errorMsg = document.getElementById('registerErrorMsg');
    if (errorMsg) {
        errorMsg.style.display = 'none';
        errorMsg.textContent = '';
    }
    if (modal) {
        modal.style.display = abrir ? 'flex' : 'none';
    }
    if (!abrir && !mantenerAccionPendiente) {
        cancelarAccionPendiente();
    }
}

function abrirModalRegistroPublico() {
    toggleLoginModal(false, true);
    const form = document.getElementById('registerForm');
    if (form) form.reset();
    toggleRegisterModal(true);
}

async function ejecutarRegistroPublico(event) {
    event.preventDefault();
    if (ejecutarRegistroPublico.enCurso) {
        return;
    }

    const errorMsg = document.getElementById('registerErrorMsg');
    const password = document.getElementById('regPassword').value;
    const confirmInput = document.getElementById('regPasswordConfirm');
    const passwordConfirm = confirmInput ? confirmInput.value : '';

    if (password !== passwordConfirm) {
        if (errorMsg) {
            errorMsg.textContent = 'Las contraseñas no coinciden';
            errorMsg.style.display = 'block';
        }
        return;
    }

    if (errorMsg) {
        errorMsg.textContent = '';
        errorMsg.style.display = 'none';
    }

    ejecutarRegistroPublico.enCurso = true;

    const form = typeof event?.target?.querySelector === 'function'
        ? event.target
        : null;
    const submitBtn = form ? form.querySelector('button[type="submit"]') : null;
    const textoOriginalBtn = submitBtn ? submitBtn.textContent : '';
    if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = 'Registrando...';
    }

    const nombre = document.getElementById('regNombre').value.trim();
    const apellido = document.getElementById('regApellido').value.trim();
    const email = document.getElementById('regEmail').value.trim();
    const telefono = document.getElementById('regTelefono').value.trim();
    const direccion = document.getElementById('regDireccion').value.trim();

    const dto = {
        nombre,
        apellido,
        email,
        password,
        telefono,
        direccion
    };

    try {
        const res = await fetch('/api/auth/register', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(dto)
        });

        if (!res.ok) {
            const mensajeBackend = await leerMensajeErrorBackend(res);
            throw new Error(mensajeBackend || 'Error al registrar la cuenta.');
        }

        const data = await res.json();
        let rolGuardar = data.rol;
        if (rolGuardar && !rolGuardar.startsWith('ROLE_')) {
            rolGuardar = 'ROLE_' + rolGuardar;
        }
        sessionStorage.setItem('sintaxis_token', data.token);
        sessionStorage.setItem('sintaxis_rol', rolGuardar);
        sessionStorage.setItem('sintaxis_email', data.email);
        if (data.idCliente) {
            sessionStorage.setItem('sintaxis_idCliente', data.idCliente);
        } else {
            sessionStorage.removeItem('sintaxis_idCliente');
        }
        sessionStorage.setItem('sintaxis_esVip', 'false');
        sessionStorage.setItem('sintaxis_puntos', '0');

        iniciarTemporizadorInactividad();
        activarCarritoDeUsuarioActual();
        toggleRegisterModal(false, true);
        actualizarUIAuth();
        alert(`¡Cuenta creada con éxito! Bienvenido, ${data.email}`);
        void sincronizarEstadoVipCliente();
        reanudarAccionPendiente();
    } catch (err) {
        console.error(err);
        errorMsg.textContent = err.message || 'Error al registrarse.';
        errorMsg.style.display = 'block';
    } finally {
        ejecutarRegistroPublico.enCurso = false;
        if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = textoOriginalBtn || 'Registrarse como Cliente';
        }
    }
}

let usuariosGlobal = [];

function toggleUserFormModal(abrir) {
    const modal = document.getElementById('userFormModal');
    const errorMsg = document.getElementById('userFormErrorMsg');
    if (errorMsg) {
        errorMsg.style.display = 'none';
        errorMsg.textContent = '';
    }
    if (modal) {
        modal.style.display = abrir ? 'flex' : 'none';
    }
}

function abrirModalNuevoUsuarioAdmin() {
    abrirModalCrearUsuario();
}

async function cargarUsuariosAdmin() {
    const token = sessionStorage.getItem('sintaxis_token');
    const tbody = document.getElementById('adminUserTableBody');
    if (!tbody) return;

    if (!token) {
        alert('Sesión expirada o no iniciada.');
        limpiarSesionLocal();
        void toggleAdminModal(false);
        toggleLoginModal(true);
        return;
    }

    tbody.innerHTML = `<tr><td colspan="8" class="loading">Cargando usuarios desde /api/auth/usuarios...</td></tr>`;

    try {
        const res = await fetch('/api/auth/usuarios', {
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (res.status === 401) {
            // El interceptor global ya limpió la sesión y notificó al usuario.
            void toggleAdminModal(false);
            return;
        }

        if (res.status === 403) {
            limpiarSesionLocal();
            void toggleAdminModal(false);
            alert('Su sesión ha expirado o no tiene permisos de Administrador. Por favor, vuelva a iniciar sesión.');
            toggleLoginModal(true);
            return;
        }

        if (!res.ok) {
            throw new Error('Error al cargar la lista de usuarios. Status: ' + res.status);
        }

        usuariosGlobal = await res.json();
        renderizarTablaUsuarios(usuariosGlobal);
    } catch (err) {
        console.error(err);
        tbody.innerHTML = `<tr><td colspan="8" class="empty-state" style="color: var(--danger-rose);">Error al cargar usuarios: ${escapeHtml(err.message)}</td></tr>`;
    }
}

function renderizarTablaUsuarios(usuarios) {
    const tbody = document.getElementById('adminUserTableBody');
    if (!tbody) return;

    if (usuarios.length === 0) {
        tbody.innerHTML = `<tr><td colspan="8" class="empty-state" style="padding: 3rem 1rem;">No hay usuarios registrados.</td></tr>`;
        return;
    }

    // Defensa adicional: garantizar el mismo orden descendente que Ventas y Clientes
    // incluso si el endpoint devolviera los registros en otro orden.
    const usuariosOrdenados = [...usuarios].sort((a, b) => {
        const idA = Number(a.idUsuario ?? a.id ?? 0);
        const idB = Number(b.idUsuario ?? b.id ?? 0);
        return idB - idA;
    });

    tbody.innerHTML = usuariosOrdenados.map(u => {
        let badgeRol = 'badge-normal';
        if (u.rol === 'ROLE_ADMIN' || u.rol === 'ADMIN') badgeRol = 'badge-warning';
        else if (u.rol === 'ROLE_EMPLEADO' || u.rol === 'EMPLEADO') badgeRol = 'badge-active';

        return `
            <tr>
                <td style="padding: 0.8rem 1rem;">
                    <div class="product-title" style="font-size: 0.85rem;">${escapeHtml(u.nombre)}</div>
                    <div style="font-size: 0.70rem; color: var(--text-muted); font-family: 'JetBrains Mono', monospace;">ID: #${u.idUsuario}</div>
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-main); font-size: 0.85rem;">
                    ${escapeHtml(u.apellido || '—')}
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-secondary); font-size: 0.85rem;">
                    ${escapeHtml(u.email)}
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-main); font-size: 0.85rem;">
                    ${escapeHtml(u.telefono || '—')}
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-secondary); font-size: 0.8rem;">
                    ${escapeHtml(u.direccion || '—')}
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="badge ${badgeRol}">${u.rol}</span>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    ${u.activo !== false ? '<span class="badge badge-active">Activo</span>' : '<span class="badge badge-inactive">Inactivo</span>'}
                </td>
                <td style="padding: 0.8rem 1rem; text-align: right; display: flex; gap: 0.5rem; justify-content: flex-end;">
                    <button type="button" class="btn btn-secondary" style="padding: 0.3rem 0.6rem; font-size: 0.75rem; border-color: var(--accent-cyan); color: var(--accent-cyan);" data-action="editar-usuario" data-user-id="${u.idUsuario}">✏️ Editar</button>
                    <button type="button" class="btn btn-secondary btn-delete" style="padding: 0.3rem 0.6rem; font-size: 0.75rem; border-color: var(--accent-magenta-line); color: var(--accent-magenta);" data-action="eliminar-usuario" data-user-id="${u.idUsuario}">🗑️ Eliminar</button>
                </td>
            </tr>
        `;
    }).join('');
}

let usuarioEnEdicionId = null;

function abrirModalCrearUsuario() {
    usuarioEnEdicionId = null;
    const modal = document.getElementById('userFormModal');
    const title = document.getElementById('userModalTitle');
    const btnSubmit = document.getElementById('userModalSubmitBtn');
    const form = document.getElementById('userForm');
    const errorMsg = document.getElementById('userFormErrorMsg');
    
    if (title) title.textContent = '➕ Registrar Nuevo Usuario (Admin)';
    if (btnSubmit) btnSubmit.textContent = 'Crear Usuario';
    if (errorMsg) errorMsg.style.display = 'none';
    if (form) form.reset();
    
    const passInput = document.getElementById('adminUserPassword');
    if (passInput) {
        passInput.required = true;
        passInput.placeholder = '••••••••';
    }

    if (modal) modal.style.display = 'flex';
}

async function abrirModalEditarUsuario(idUsuario) {
    usuarioEnEdicionId = idUsuario;
    const token = sessionStorage.getItem('sintaxis_token');
    const modal = document.getElementById('userFormModal');
    const title = document.getElementById('userModalTitle');
    const btnSubmit = document.getElementById('userModalSubmitBtn');
    const errorMsg = document.getElementById('userFormErrorMsg');
    
    if (title) title.textContent = '✏️ Editar Usuario (Admin)';
    if (btnSubmit) btnSubmit.textContent = 'Guardar Cambios';
    if (errorMsg) errorMsg.style.display = 'none';

    try {
        const res = await fetch(`/api/auth/usuarios/${idUsuario}`, {
            headers: { 'Authorization': 'Bearer ' + token }
        });
        if (!res.ok) throw new Error('No se pudo obtener la información del usuario.');
        const u = await res.json();

        document.getElementById('adminUserNombre').value = u.nombre || '';
        document.getElementById('adminUserApellido').value = u.apellido || '';
        document.getElementById('adminUserEmail').value = u.email || '';
        document.getElementById('adminUserTelefono').value = u.telefono || '';
        document.getElementById('adminUserDireccion').value = u.direccion || '';
        document.getElementById('adminUserRol').value = u.rol.replace('ROLE_', '');
        
        const passInput = document.getElementById('adminUserPassword');
        if (passInput) {
            passInput.value = '';
            passInput.required = false;
            passInput.placeholder = 'Dejar en blanco para mantener contraseña';
        }

        if (modal) modal.style.display = 'flex';
    } catch (err) {
        console.error(err);
        alert('Error al cargar datos del usuario para editar.');
    }
}

// Frases estándar que Spring usa como `error` cuando no hay un handler propio;
// mostrarlas tal cual no aporta información útil al usuario final.
const MENSAJES_ERROR_GENERICOS_BACKEND = new Set([
    'bad request', 'unauthorized', 'forbidden', 'not found',
    'conflict', 'internal server error', 'unprocessable entity'
]);

/**
 * Lee el cuerpo JSON de una respuesta de error del backend y devuelve el mensaje
 * que haya enviado (campo `message` o `error`). Devuelve null si el cuerpo no es
 * JSON válido o no trae un mensaje utilizable, para permitir un fallback genérico.
 */
async function leerMensajeErrorBackend(res) {
    try {
        const cuerpo = await res.clone().json();
        if (cuerpo && typeof cuerpo === 'object') {
            const mensaje = cuerpo.message || cuerpo.error;
            if (typeof mensaje === 'string' && mensaje.trim()) {
                const limpio = mensaje.trim();
                if (!MENSAJES_ERROR_GENERICOS_BACKEND.has(limpio.toLowerCase())) {
                    return limpio;
                }
            }
        }
    } catch (e) {
        // El cuerpo no es JSON válido: se usará el mensaje genérico.
    }
    return null;
}

async function mensajeErrorUsuarioAdmin(res, accion) {
    const mensajeBackend = await leerMensajeErrorBackend(res);
    if (mensajeBackend) {
        return mensajeBackend;
    }
    if (res.status === 409) {
        return 'Error: El correo electrónico ya está registrado. Por favor, usa otro.';
    }
    if (res.status === 400) {
        return 'Error: Los datos ingresados no son válidos. Revisa el formulario.';
    }
    if (res.status === 401) {
        return 'Error: Tu sesión expiró. Inicia sesión nuevamente.';
    }
    if (res.status === 403) {
        return 'Error: No tienes permisos para realizar esta acción.';
    }
    if (res.status >= 500) {
        return 'Error del servidor. Intenta nuevamente más tarde.';
    }
    return `Error al ${accion}. Intenta nuevamente.`;
}

async function guardarUsuarioAdmin(event) {
    event.preventDefault();
    if (guardarUsuarioAdmin.enCurso) {
        return;
    }
    guardarUsuarioAdmin.enCurso = true;

    const token = sessionStorage.getItem('sintaxis_token');
    const errorMsg = document.getElementById('userFormErrorMsg');
    errorMsg.style.display = 'none';
    const form = typeof event?.target?.querySelector === 'function'
        ? event.target
        : null;
    const submitBtn = form ? form.querySelector('button[type="submit"]') : null;
    const textoOriginalBtn = submitBtn ? submitBtn.textContent : '';
    if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = 'Guardando...';
    }

    const nombre = document.getElementById('adminUserNombre').value.trim();
    const apellido = document.getElementById('adminUserApellido').value.trim();
    const email = document.getElementById('adminUserEmail').value.trim();
    const telefono = document.getElementById('adminUserTelefono').value.trim();
    const direccion = document.getElementById('adminUserDireccion').value.trim();
    const password = document.getElementById('adminUserPassword').value;
    const rol = document.getElementById('adminUserRol').value;

    try {
        if (usuarioEnEdicionId) {
            // Modo Edición (PUT)
            const dto = { nombre, apellido, email, telefono, direccion, password: password || null, rol, activo: true };
            const res = await fetch(`/api/auth/usuarios/${usuarioEnEdicionId}`, {
                method: 'PUT',
                headers: {
                    'Content-Type': 'application/json',
                    'Authorization': 'Bearer ' + token
                },
                body: JSON.stringify(dto)
            });

            if (!res.ok) {
                throw new Error(await mensajeErrorUsuarioAdmin(res, 'actualizar el usuario'));
            }

            alert('¡Usuario actualizado con éxito!');
        } else {
            // Modo Creación (POST) — endpoint exclusivo de ADMIN.
            const dto = { nombre, apellido, email, telefono, direccion, password, rol };
            const res = await fetch('/api/auth/usuarios', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'Authorization': 'Bearer ' + token
                },
                body: JSON.stringify(dto)
            });

            if (!res.ok) {
                throw new Error(await mensajeErrorUsuarioAdmin(res, 'crear el usuario'));
            }

            alert(`¡Usuario ${rol} creado con éxito!`);
        }

        toggleUserFormModal(false);
        void cargarUsuariosAdmin();
    } catch (err) {
        console.error(err);
        errorMsg.textContent = err instanceof TypeError
            ? 'Error: No se pudo conectar con el servidor. Verifica tu conexión e intenta nuevamente.'
            : (err.message || 'Error al guardar usuario.');
        errorMsg.style.display = 'block';
    } finally {
        guardarUsuarioAdmin.enCurso = false;
        if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = textoOriginalBtn || 'Guardar Cambios';
        }
    }
}

async function eliminarUsuarioAdmin(idUsuario, emailUsuario) {
    const adminEmail = sessionStorage.getItem('sintaxis_email');
    if (adminEmail && adminEmail.toLowerCase() === emailUsuario.toLowerCase()) {
        alert('Acción no permitida: No puedes eliminar tu propia cuenta de administrador.');
        return;
    }

    if (!confirm(`¿Estás seguro de que deseas eliminar al usuario #${idUsuario} (${emailUsuario})?`)) {
        return;
    }

    const token = sessionStorage.getItem('sintaxis_token');
    try {
        const res = await fetch(`/api/auth/usuarios/${idUsuario}`, {
            method: 'DELETE',
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || 'Error al eliminar el usuario.');
        }

        alert('Usuario eliminado correctamente.');
        void cargarUsuariosAdmin();
    } catch (err) {
        console.error(err);
        alert('Error: ' + err.message);
    }
}

// --- Panel Admin & CRUD con JWT ---
let adminTabActiva = 'todos';

/**
 * Verificación real de la sesión contra el backend. Nunca se confía únicamente
 * en el rol guardado en localStorage (que puede ser manipulado desde el navegador).
 */
async function verificarAccesoAdminServidor(token) {
    try {
        const res = await fetch('/api/auth/perfil', {
            headers: { 'Authorization': 'Bearer ' + token }
        });
        if (!res.ok) return { autorizado: false, status: res.status };

        const perfil = await res.json();
        const rol = String(perfil.rol || '').replace(/^ROLE_/, '');
        return {
            autorizado: rol === 'ADMIN' || rol === 'EMPLEADO',
            rol,
            status: res.status,
            perfil
        };
    } catch (err) {
        console.error('No se pudo verificar la sesión contra el servidor', err);
        return { autorizado: false, status: 0 };
    }
}

function limpiarSesionLocal() {
    vaciarCarrito();
    limpiarAuthLocalStorage();
    cancelarAccionPendiente();
    window.ventasClienteCache = {};
    detenerTemporizadorInactividad();
    actualizarUIAuth();
}

async function toggleAdminModal(abrir) {
    const token = sessionStorage.getItem('sintaxis_token');
    const rolLocal = sessionStorage.getItem('sintaxis_rol');

    if (abrir) {
        if (!token || (rolLocal !== 'ROLE_ADMIN' && rolLocal !== 'ROLE_EMPLEADO' && rolLocal !== 'ADMIN' && rolLocal !== 'EMPLEADO')) {
            mostrarToast('Acceso denegado: no tenés permisos de Administrador o Empleado.', 'error');
            return;
        }

        const verificacion = await verificarAccesoAdminServidor(token);
        if (!verificacion.autorizado) {
            if (verificacion.status === 401) {
                // El interceptor global ya limpió la sesión y notificó al usuario.
                if (sessionStorage.getItem('sintaxis_token')) {
                    limpiarSesionLocal();
                    mostrarToast('Tu sesión expiró o no tenés permisos. Iniciá sesión nuevamente.', 'error');
                }
                return;
            }
            if (verificacion.status === 403) {
                mostrarToast('No tenés permisos de Administrador o Empleado.', 'error');
                return;
            }
            mostrarToast('No se pudo verificar la sesión con el servidor. Intentá nuevamente.', 'error');
            return;
        }

        // El rol autoritativo es el que devuelve el backend.
        sessionStorage.setItem('sintaxis_rol', 'ROLE_' + verificacion.rol);
    }

    const modal = document.getElementById('adminModal');
    if (abrir) {
        modal.style.display = 'flex';
        if (typeof cargarProductos === 'function') {
            // Asegura stockMinimo/activo actualizados con el JWT del staff.
            await cargarProductos();
        }
        actualizarContadorStockCritico();
        cambiarAdminTab('todos');
    } else {
        modal.style.display = 'none';
    }
}

function cambiarAdminTab(tab) {
    adminTabActiva = tab;
    const prodSection = document.getElementById('adminProductsSection');
    const userSection = document.getElementById('adminUsersSection');
    const ventasSection = document.getElementById('adminVentasSection');
    const clientesSection = document.getElementById('adminClientesSection');
    const searchInput = document.getElementById('adminSearchInput');

    ['todos', 'celulares', 'accesorios', 'stock-critico', 'usuarios', 'clientes', 'subcategorias', 'ventas'].forEach(t => {
        const btn = document.getElementById(`admin-tab-${t}`);
        if (btn) {
            if (t === tab) {
                btn.style.background = 'var(--accent-cyan)';
                btn.style.color = '#090A0F';
                btn.style.fontWeight = '600';
                btn.style.border = 'none';
            } else {
                btn.style.background = 'transparent';
                btn.style.color = t === 'stock-critico' ? 'var(--accent-magenta)' : 'var(--text-secondary)';
                btn.style.fontWeight = '400';
                btn.style.border = t === 'stock-critico' ? '1px solid var(--accent-magenta-line)' : '1px solid var(--border-color)';
            }
        }
    });

    const headerActionsContainer = document.getElementById('adminHeaderActions');
    const existingBtn = document.getElementById('btnAdminAccionPrincipal');
    if (existingBtn) existingBtn.remove();

    if (tab === 'usuarios') {
        if (prodSection) prodSection.style.display = 'none';
        if (userSection) userSection.style.display = 'block';
        const subcatSection = document.getElementById('adminSubcategoriasSection');
        if (subcatSection) subcatSection.style.display = 'none';
        if (ventasSection) ventasSection.style.display = 'none';
        if (clientesSection) clientesSection.style.display = 'none';
        if (searchInput) searchInput.style.display = 'none';
        
        if (headerActionsContainer) {
            const newBtn = document.createElement('button');
            newBtn.id = 'btnAdminAccionPrincipal';
            newBtn.className = 'btn btn-primary';
            newBtn.innerHTML = '➕ Nuevo Usuario';
            newBtn.addEventListener('click', abrirModalNuevoUsuarioAdmin);
            headerActionsContainer.prepend(newBtn);
        }

        void cargarUsuariosAdmin();
    } else if (tab === 'clientes') {
        if (prodSection) prodSection.style.display = 'none';
        if (userSection) userSection.style.display = 'none';
        const subcatSection = document.getElementById('adminSubcategoriasSection');
        if (subcatSection) subcatSection.style.display = 'none';
        if (ventasSection) ventasSection.style.display = 'none';
        if (clientesSection) clientesSection.style.display = 'block';
        if (searchInput) searchInput.style.display = 'none';

        void cargarClientesAdmin();
    } else if (tab === 'subcategorias') {
        if (prodSection) prodSection.style.display = 'none';
        if (userSection) userSection.style.display = 'none';
        const subcatSection = document.getElementById('adminSubcategoriasSection');
        if (subcatSection) subcatSection.style.display = 'flex';
        if (ventasSection) ventasSection.style.display = 'none';
        if (clientesSection) clientesSection.style.display = 'none';
        if (searchInput) searchInput.style.display = 'none';

        if (headerActionsContainer) {
            const newBtn = document.createElement('button');
            newBtn.id = 'btnAdminAccionPrincipal';
            newBtn.className = 'btn btn-primary';
            newBtn.style.background = 'rgba(56, 189, 248, 0.15)';
            newBtn.style.color = 'var(--accent-cyan)';
            newBtn.style.borderColor = 'rgba(56, 189, 248, 0.3)';
            newBtn.innerHTML = '+ Nueva Subcategoría';
            newBtn.addEventListener('click', abrirModalNuevaSubcategoria);
            headerActionsContainer.prepend(newBtn);
        }

        void cargarSubcategoriasAdmin();
    } else if (tab === 'ventas') {
        if (prodSection) prodSection.style.display = 'none';
        if (userSection) userSection.style.display = 'none';
        const subcatSection = document.getElementById('adminSubcategoriasSection');
        if (subcatSection) subcatSection.style.display = 'none';
        if (ventasSection) ventasSection.style.display = 'flex';
        if (clientesSection) clientesSection.style.display = 'none';
        if (searchInput) {
            searchInput.style.display = 'none';
            searchInput.value = ''; // limpiar búsqueda al cambiar de pestaña
        }

        void cargarVentasAdmin();
    } else {
        if (prodSection) prodSection.style.display = 'block';
        if (userSection) userSection.style.display = 'none';
        const subcatSection = document.getElementById('adminSubcategoriasSection');
        if (subcatSection) subcatSection.style.display = 'none';
        if (ventasSection) ventasSection.style.display = 'none';
        if (clientesSection) clientesSection.style.display = 'none';
        if (searchInput) searchInput.style.display = 'block';

        if (headerActionsContainer) {
            const newBtn = document.createElement('button');
            newBtn.id = 'btnAdminAccionPrincipal';
            newBtn.className = 'btn btn-primary';
            newBtn.innerHTML = '➕ Nuevo Producto';
            newBtn.addEventListener('click', () => { void abrirModalFormProducto('crear'); });
            headerActionsContainer.prepend(newBtn);
        }

        filtrarProductosAdmin();
    }
}

let clientesGlobal = [];

async function cargarClientesAdmin() {
    const token = sessionStorage.getItem('sintaxis_token');
    const tbody = document.getElementById('adminClienteTableBody');
    if (!tbody) return;

    if (!token) {
        alert('Sesión expirada o no iniciada.');
        void toggleAdminModal(false);
        toggleLoginModal(true);
        return;
    }

    tbody.innerHTML = `<tr><td colspan="5" class="loading">Cargando clientes desde /api/clientes...</td></tr>`;

    try {
        const res = await fetch('/api/clientes', {
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (res.status === 401) {
            // El interceptor global ya limpió la sesión y notificó al usuario.
            void toggleAdminModal(false);
            return;
        }

        if (res.status === 403) {
            limpiarSesionLocal();
            void toggleAdminModal(false);
            alert('No tiene permisos para ver el listado de clientes.');
            toggleLoginModal(true);
            return;
        }

        if (!res.ok) {
            throw new Error('Error al cargar clientes. Status: ' + res.status);
        }

        const jsonC = await res.json();
        clientesGlobal = Array.isArray(jsonC) ? jsonC : (jsonC.content || []);
        renderizarTablaClientes(clientesGlobal);
    } catch (err) {
        console.error(err);
        tbody.innerHTML = `<tr><td colspan="5" class="empty-state" style="color: var(--danger-rose);">Error al cargar clientes: ${escapeHtml(err.message)}</td></tr>`;
    }
}

function renderizarTablaClientes(clientes) {
    const tbody = document.getElementById('adminClienteTableBody');
    if (!tbody) return;

    if (clientes.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7" class="empty-state" style="padding: 3rem 1rem;">No hay clientes registrados en el sistema.</td></tr>`;
        return;
    }

    // Defensa adicional: garantizar el mismo orden descendente que Ventas
    // incluso si el endpoint devolviera los registros en otro orden.
    const clientesOrdenados = [...clientes].sort((a, b) => {
        const idA = Number(a.idCliente ?? a.id ?? 0);
        const idB = Number(b.idCliente ?? b.id ?? 0);
        return idB - idA;
    });

    tbody.innerHTML = clientesOrdenados.map(c => {
        const nombreCompleto = `${c.nombre || ''} ${c.apellido || ''}`.trim() || 'Sin Nombre';
        const email = c.email || 'Sin email';
        const telefono = c.telefono || 'Sin tel.';
        const direccion = c.direccion || 'Sin dir.';
        const idCliente = c.idCliente || c.id;
        const puntos = c.puntosAcumulados !== undefined ? c.puntosAcumulados : 0;

        return `
            <tr>
                <td style="padding: 0.8rem 1rem;">
                    <div class="product-title" style="font-size: 0.85rem;">${escapeHtml(nombreCompleto)}</div>
                    <div style="font-size: 0.70rem; color: var(--text-muted); font-family: 'JetBrains Mono', monospace;">ID: #${idCliente}</div>
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-secondary); font-size: 0.85rem;">
                    ${escapeHtml(email)}
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-main); font-size: 0.85rem;">
                    ${escapeHtml(telefono)}
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-secondary); font-size: 0.8rem;">
                    ${escapeHtml(direccion)}
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="badge badge-active">Activo</span>
                </td>
                <td style="padding: 0.8rem 1rem; font-family: 'JetBrains Mono', monospace; color: var(--accent-cyan); font-size: 0.85rem;">
                    🌟 ${puntos} pts
                </td>
                <td style="padding: 0.8rem 1rem; text-align: right; display: flex; gap: 0.5rem; justify-content: flex-end; align-items: center;">
                    <button type="button" class="btn btn-secondary" style="padding: 0.3rem 0.6rem; font-size: 0.75rem;" data-action="editar-cliente" data-cliente-id="${idCliente}">✏️ Editar</button>
                    <button type="button" class="btn btn-secondary btn-delete" style="padding: 0.3rem 0.6rem; font-size: 0.75rem; border-color: var(--accent-magenta-line); color: var(--accent-magenta);" data-action="eliminar-cliente" data-cliente-id="${idCliente}">🗑️ Eliminar</button>
                </td>
            </tr>
        `;
    }).join('');
}

function toggleClienteFormModal(show) {
    const modal = document.getElementById('clienteFormModal');
    const errorMsg = document.getElementById('clienteFormErrorMsg');
    if (modal) {
        modal.style.display = show ? 'flex' : 'none';
        if (!show && errorMsg) {
            errorMsg.style.display = 'none';
        }
    }
}

function abrirEditarCliente(cliente) {
    const id = cliente.idCliente || cliente.id;
    document.getElementById('formClienteId').value = id;
    document.getElementById('formClienteNombre').value = cliente.nombre || '';
    document.getElementById('formClienteApellido').value = cliente.apellido || '';
    document.getElementById('formClienteEmail').value = cliente.email || '';
    document.getElementById('formClienteTelefono').value = cliente.telefono || '';
    document.getElementById('formClienteDireccion').value = cliente.direccion || '';

    toggleClienteFormModal(true);
}

async function guardarClienteAdmin(event) {
    event.preventDefault();
    if (guardarClienteAdmin.enCurso) {
        return;
    }
    guardarClienteAdmin.enCurso = true;

    const token = sessionStorage.getItem('sintaxis_token');
    const errorMsg = document.getElementById('clienteFormErrorMsg');
    if (errorMsg) errorMsg.style.display = 'none';
    const form = typeof event?.target?.querySelector === 'function'
        ? event.target
        : null;
    const submitBtn = form ? form.querySelector('button[type="submit"]') : null;
    const textoOriginalBtn = submitBtn ? submitBtn.textContent : '';
    if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = 'Guardando...';
    }

    const id = document.getElementById('formClienteId').value;
    const nombre = document.getElementById('formClienteNombre').value.trim();
    const apellido = document.getElementById('formClienteApellido').value.trim();
    const email = document.getElementById('formClienteEmail').value.trim();
    const telefono = document.getElementById('formClienteTelefono').value.trim();
    const direccion = document.getElementById('formClienteDireccion').value.trim();

    const dto = {
        nombre,
        apellido,
        email,
        telefono,
        direccion
    };

    try {
        let url = '/api/clientes';
        let method = 'POST';

        if (id) {
            url = `/api/clientes/${id}`;
            method = 'PUT';
        }

        const res = await fetch(url, {
            method: method,
            headers: {
                'Content-Type': 'application/json',
                'Authorization': 'Bearer ' + token
            },
            body: JSON.stringify(dto)
        });

        if (!res.ok) {
            const errData = await res.json().catch(() => ({}));
            throw new Error(errData.message || 'Error al guardar el cliente.');
        }

        toggleClienteFormModal(false);
        alert(id ? '✅ ¡Cliente actualizado exitosamente!' : '✅ ¡Cliente creado exitosamente!');
        void cargarClientesAdmin();
    } catch (err) {
        console.error(err);
        if (errorMsg) {
            errorMsg.textContent = err.message;
            errorMsg.style.display = 'block';
        } else {
            alert('Error: ' + err.message);
        }
    } finally {
        guardarClienteAdmin.enCurso = false;
        if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = textoOriginalBtn || 'Guardar Cambios';
        }
    }
}

async function eliminarClienteAdmin(idCliente, nombreCliente) {
    if (!confirm(`¿Estás seguro de que deseas dar de baja (borrado lógico) al cliente #${idCliente} (${nombreCliente})?`)) {
        return;
    }

    const token = sessionStorage.getItem('sintaxis_token');
    try {
        const res = await fetch(`/api/clientes/${idCliente}`, {
            method: 'DELETE',
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (!res.ok) {
            const errData = await res.json().catch(() => ({}));
            throw new Error(errData.message || 'Error al eliminar el cliente.');
        }

        alert('Cliente dado de baja correctamente.');
        void cargarClientesAdmin();
    } catch (err) {
        console.error(err);
        alert('Error: ' + err.message);
    }
}

let ventasGlobal = [];

async function cargarVentasAdmin() {
    const token = sessionStorage.getItem('sintaxis_token');
    const tbody = document.getElementById('adminVentasTableBody');
    if (!tbody) return;

    if (!token) {
        alert('Sesión expirada o no iniciada.');
        void toggleAdminModal(false);
        toggleLoginModal(true);
        return;
    }

    tbody.innerHTML = `<tr><td colspan="6" class="loading">Cargando historial de ventas desde /api/ventas...</td></tr>`;

    try {
        const res = await fetch('/api/ventas', {
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (res.status === 401) {
            // El interceptor global ya limpió la sesión y notificó al usuario.
            void toggleAdminModal(false);
            return;
        }

        if (res.status === 403) {
            const rolActual = sessionStorage.getItem('sintaxis_rol');
            if (rolActual === 'ROLE_CLIENTE' || rolActual === 'CLIENTE') {
                void toggleAdminModal(false);
                alert('La sección de gestión de ventas está reservada para Administradores y Empleados.');
                return;
            }
            limpiarSesionLocal();
            void toggleAdminModal(false);
            alert('No tiene permisos de Administrador o Empleado para ver el reporte de ventas.');
            toggleLoginModal(true);
            return;
        }

        if (!res.ok) {
            throw new Error('Error al cargar ventas. Status: ' + res.status);
        }

        const jsonV = await res.json();
        ventasGlobal = Array.isArray(jsonV) ? jsonV : (jsonV.content || []);
        // Sort reverse chronological order (newest first: today, yesterday, etc.)
        ventasGlobal.sort((a, b) => {
            const dateA = a.fecha ? new Date(a.fecha).getTime() : 0;
            const dateB = b.fecha ? new Date(b.fecha).getTime() : 0;
            if (dateB !== dateA) {
                return dateB - dateA;
            }
            return (b.idVenta || 0) - (a.idVenta || 0);
        });
        window.ventasAdminCache = {};
        ventasGlobal.forEach(v => {
            if (v?.idVenta !== undefined) {
                window.ventasAdminCache[String(v.idVenta)] = v;
            }
        });
        renderizarTablaVentas(ventasGlobal);
    } catch (err) {
        console.error(err);
        tbody.innerHTML = `<tr><td colspan="6" class="empty-state" style="color: var(--danger-rose);">Error al cargar ventas: ${escapeHtml(err.message)}</td></tr>`;
    }
}

function renderizarTablaVentas(ventas) {
    const tbody = document.getElementById('adminVentasTableBody');
    const totalIngresosEl = document.getElementById('adminVentasTotalIngresos');
    const totalCountEl = document.getElementById('adminVentasTotalCount');
    if (!tbody) return;

    totalCountEl.textContent = ventas.length;
    
    const totalIngresos = ventas
        .filter(v => v.estado === 'Pagada' || v.estado === 'Entregada')
        .reduce((sum, v) => sum + (v.total || 0), 0);
    
    totalIngresosEl.textContent = '$' + totalIngresos.toLocaleString('es-ES', { minimumFractionDigits: 2 });

    if (ventas.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6" class="empty-state" style="padding: 3rem 1rem;">No hay ventas registradas en el sistema.</td></tr>`;
        return;
    }

    tbody.innerHTML = ventas.map(v => {
        let badgeEstado = 'badge-normal';
        if (v.estado === 'Pagada' || v.estado === 'Entregada') badgeEstado = 'badge-active';
        else if (v.estado === 'Pendiente') badgeEstado = 'badge-warning';
        else if (v.estado === 'Rechazada' || v.estado === 'Reembolsada' || v.estado === 'Contracargo') badgeEstado = 'badge-warning';
        else if (v.estado === 'Cancelada') badgeEstado = 'badge-inactive';

        const fechaFormateada = v.fecha ? new Date(v.fecha).toLocaleString('es-ES', { dateStyle: 'short', timeStyle: 'short' }) : 'Fecha no disp.';
        const clienteNombre = v.clienteNombre || v.clienteEmail || `Cliente #${v.idCliente || 'N/A'}`;

        return `
            <tr>
                <td style="padding: 0.8rem 1rem; font-family: 'JetBrains Mono', monospace; font-weight: 600; color: var(--accent-cyan);">
                    #${v.idVenta}
                </td>
                <td style="padding: 0.8rem 1rem; color: var(--text-secondary); font-size: 0.8rem;">
                    ${fechaFormateada}
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <div style="font-weight: 500;">${escapeHtml(clienteNombre)}</div>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="mono" style="font-weight: 600; color: var(--text-main);">$${Number(v.total || 0).toLocaleString('es-ES', { minimumFractionDigits: 2 })}</span>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="badge ${badgeEstado}">${v.estado}</span>
                </td>
                <td style="padding: 0.8rem 1rem; text-align: right;">
                    <div style="display: flex; align-items: center; justify-content: flex-end; gap: 0.4rem; flex-wrap: wrap;">
                        <button type="button" class="btn btn-secondary" style="padding: 0.3rem 0.6rem; font-size: 0.72rem; white-space: nowrap;" data-action="ver-detalle-venta" data-venta-id="${v.idVenta}">🔍 Ver detalle</button>
                        <select data-change-action="cambiar-estado-venta" data-venta-id="${v.idVenta}" style="background: var(--bg-canvas); border: 1px solid var(--border-color); color: var(--text-main); padding: 0.3rem 0.5rem; border-radius: var(--radius); font-size: 0.75rem;">
                            <option value="" disabled selected>Cambiar estado...</option>
                            <option value="Pendiente">Pendiente</option>
                            <option value="Pagada">Pagada</option>
                            <option value="Entregada">Entregada</option>
                            <option value="Rechazada">Rechazada</option>
                            <option value="Reembolsada">Reembolsada</option>
                            <option value="Contracargo">Contracargo</option>
                            <option value="Cancelada">Cancelada</option>
                        </select>
                    </div>
                </td>
            </tr>
        `;
    }).join('');
}

async function abrirDetalleVentaAdmin(idVenta) {
    const modal = document.getElementById('receiptModal');
    const content = document.getElementById('receiptModalContent');
    const title = document.getElementById('receiptModalTitle');
    if (!modal || !content) return;

    let venta = window.ventasAdminCache[String(idVenta)] || ventasGlobal.find(v => String(v.idVenta) === String(idVenta));
    if (!venta || !Array.isArray(venta.detalles)) {
        const token = sessionStorage.getItem('sintaxis_token');
        try {
            const res = await fetch(`/api/ventas/${idVenta}`, {
                headers: { 'Authorization': 'Bearer ' + token }
            });
            if (!res.ok) throw new Error('No se pudo cargar el detalle de la venta.');
            venta = await res.json();
            window.ventasAdminCache[String(idVenta)] = venta;
        } catch (err) {
            console.error(err);
            mostrarToast(err.message || 'Error al cargar el detalle de la venta.', 'error');
            return;
        }
    }

    reciboVentaActual = venta;
    if (title) title.textContent = `🧾 Detalle de venta #${idVenta}`;
    content.innerHTML = generarReciboVentaHtml(venta);
    modal.style.display = 'flex';
    document.body.style.overflow = 'hidden';
}

async function cambiarEstadoVentaAdmin(idVenta, nuevoEstado) {
    const token = sessionStorage.getItem('sintaxis_token');
    if (!token) {
        alert('Sesión expirada.');
        return;
    }

    if (!confirm(`¿Desea cambiar el estado de la venta #${idVenta} a "${nuevoEstado}"?`)) {
        void cargarVentasAdmin();
        return;
    }

    try {
        const res = await fetch(`/api/ventas/${idVenta}/estado?estado=${encodeURIComponent(nuevoEstado)}`, {
            method: 'PATCH',
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || 'No se pudo actualizar el estado de la venta.');
        }

        alert(`¡Venta #${idVenta} actualizada a "${nuevoEstado}" con éxito!`);
        void cargarVentasAdmin();
    } catch (err) {
        console.error(err);
        alert(err.message || 'Error al cambiar estado de venta.');
        void cargarVentasAdmin();
    }
}

function cargarProductosAdmin() {
    actualizarContadorStockCritico();
    filtrarProductosAdmin();
}

function filtrarProductosAdmin() {
    let fuente = [];
    if (adminTabActiva === 'todos') {
        fuente = [...celularesGlobal, ...accesoriosGlobal];
    } else if (adminTabActiva === 'celulares') {
        fuente = celularesGlobal;
    } else if (adminTabActiva === 'accesorios') {
        fuente = accesoriosGlobal;
    } else if (adminTabActiva === 'stock-critico') {
        fuente = [...celularesGlobal, ...accesoriosGlobal].filter(p => esStockCritico(p));
    }

    const query = (document.getElementById('adminSearchInput')?.value || '').trim().toLowerCase();

    const filtrados = fuente.filter(p => {
        return !query ||
            p.nombre?.toLowerCase().includes(query) ||
            p.marca?.toLowerCase().includes(query) ||
            p.descripcion?.toLowerCase().includes(query) ||
            p.modelo?.toLowerCase().includes(query) ||
            (obtenerNombreSubcategoria(p).toLowerCase().includes(query));
    });

    renderizarTablaAdmin(filtrados);
}

function renderizarTablaAdmin(productos) {
    const tbody = document.getElementById('adminProductTableBody');
    if (!tbody) return;

    if (productos.length === 0) {
        tbody.innerHTML = `<tr><td colspan="6" class="empty-state" style="padding: 3rem 1rem;">
            <strong>No hay productos registrados o coincidentes.</strong>
        </td></tr>`;
        return;
    }

    // Celulares y accesorios se ordenan por subcategoría ASC + id DESC
    // (nulos al final), preservando la posición relativa en las vistas mixtas.
    const accesoriosOrdenados = ordenarAccesorios(productos.filter(p => p._tipo === 'accesorio'));
    const celularesOrdenados = ordenarCelulares(productos.filter(p => p._tipo === 'celular'));
    let indiceAccesorio = 0;
    let indiceCelular = 0;
    const productosOrdenados = productos.map(p => {
        if (p._tipo === 'accesorio') return accesoriosOrdenados[indiceAccesorio++];
        if (p._tipo === 'celular') return celularesOrdenados[indiceCelular++];
        return p;
    });

    tbody.innerHTML = productosOrdenados.map(p => {
        const idProd = p.idProducto || p.id;
        const tipo = p._tipo;
        let imagenDefault = 'https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=100&auto=format&fit=crop&q=60';
        if (p.imagenUrl && p.imagenUrl.trim() !== '') {
            imagenDefault = p.imagenUrl.startsWith('http://localhost:8080/api/productos/')
                ? p.imagenUrl.replace('/api/productos/', '/api/imagenes/')
                : p.imagenUrl;
        }
        const esStockBajo = esStockCritico(p);

        return `
            <tr>
                <td style="padding: 0.8rem 1rem;">
                    <div class="product-cell">
                        <img src="${escapeHtml(imagenDefault)}" alt="${escapeHtml(p.nombre || 'Producto')}" class="product-img" style="width: 36px; height: 36px;">
                        <div>
                            <div class="product-title" style="font-size: 0.85rem;">${escapeHtml(p.nombre)}</div>
                            <div style="font-size: 0.70rem; color: var(--text-muted); font-family: 'JetBrains Mono', monospace;">ID: #${idProd}</div>
                        </div>
                    </div>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="badge badge-normal" style="font-size: 0.7rem;">${tipo === 'celular' ? 'Celular' : 'Accesorio'}</span>
                    <div style="font-size: 0.75rem; color: var(--text-secondary); margin-top: 0.1rem;">${escapeHtml(p.marca || 'Genérica')}</div>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span style="font-size: 0.85rem; color: var(--accent-cyan); font-weight: 500;">${escapeHtml(obtenerNombreSubcategoria(p) || 'N/A')}</span>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="mono admin-price" style="font-weight: 600; color: var(--accent-gold);">$${Number(p.precio || 0).toLocaleString('es-ES', { minimumFractionDigits: 2 })}</span>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    <span class="mono ${esStockBajo ? 'badge badge-warning' : ''}" style="${esStockBajo ? '' : 'font-weight: 500;'}">
                        ${p.stock} un.
                    </span>
                </td>
                <td style="padding: 0.8rem 1rem;">
                    ${p.activo !== false ? '<span class="badge badge-active">Activo</span>' : '<span class="badge badge-inactive">Inactivo</span>'}
                </td>
                <td style="padding: 0.8rem 1rem; text-align: right;">
                    <div style="display: flex; gap: 0.35rem; justify-content: flex-end;">
                        <button type="button" class="btn btn-secondary" style="padding: 0.25rem 0.6rem; font-size: 0.75rem; color: var(--accent-cyan); border-color: rgba(6,182,212,0.3);" data-action="agregar-stock-producto" data-product-id="${idProd}" data-product-tipo="${tipo}">
                            📦 + Stock
                        </button>
                        <button type="button" class="btn btn-secondary" style="padding: 0.25rem 0.6rem; font-size: 0.75rem;" data-action="editar-producto" data-product-id="${idProd}" data-product-tipo="${tipo}">
                            ✏️ Editar
                        </button>
                        <button type="button" class="btn btn-secondary btn-delete" style="padding: 0.25rem 0.6rem; font-size: 0.75rem; color: var(--accent-magenta); border-color: var(--accent-magenta-line);" data-action="eliminar-producto" data-product-id="${idProd}" data-product-tipo="${tipo}">
                            🗑️ Eliminar
                        </button>
                    </div>
                </td>
            </tr>
        `;
    }).join('');
}

function toggleProductFormModal(abrir) {
    const modal = document.getElementById('productFormModal');
    const errorMsg = document.getElementById('productFormErrorMsg');
    if (errorMsg) {
        errorMsg.style.display = 'none';
        errorMsg.textContent = '';
    }
    if (modal) {
        modal.style.display = abrir ? 'flex' : 'none';
    }
}

function actualizarCamposTipoForm() {
    const tipo = document.getElementById('formTipoProducto').value;
    const camposCelular = document.getElementById('camposCelularGroup');
    const camposAccesorio = document.getElementById('camposAccesorioGroup');

    if (tipo === 'celular') {
        camposCelular.style.display = 'flex';
        camposAccesorio.style.display = 'none';
    } else {
        camposCelular.style.display = 'none';
        camposAccesorio.style.display = 'flex';
    }
}

async function abrirModalFormProducto(modo, producto = null) {
    // Se espera la carga para que los selects de subcategoría estén poblados
    // antes de asignar el valor del producto en modo edición.
    await cargarSubcategorias();
    const form = document.getElementById('productForm');
    if (form) form.reset();

    const title = document.getElementById('productFormTitle');
    const selectTipo = document.getElementById('formTipoProducto');
    const btnSubmit = document.getElementById('btnSubmitForm');
    const idInput = document.getElementById('formProductId');

    if (modo === 'crear') {
        title.textContent = '➕ Registrar Nuevo Producto';
        btnSubmit.textContent = 'Guardar Producto';
        idInput.value = '';
        selectTipo.disabled = false;
        selectTipo.value = 'celular';
    } else if (modo === 'editar' && producto) {
        title.textContent = `✏️ Editar Producto #${producto.idProducto || producto.id}`;
        btnSubmit.textContent = 'Actualizar Producto';
        idInput.value = producto.idProducto || producto.id;
        
        selectTipo.value = producto._tipo || 'celular';
        selectTipo.disabled = true;

        document.getElementById('formNombre').value = producto.nombre || '';
        document.getElementById('formMarca').value = producto.marca || '';
        document.getElementById('formDescripcion').value = producto.descripcion || '';
        document.getElementById('formPrecio').value = producto.precio || 0;
        document.getElementById('formStock').value = producto.stock || 0;
        document.getElementById('formStockMinimo').value = producto.stockMinimo !== undefined ? producto.stockMinimo : 5;
        document.getElementById('formImagenUrl').value = producto.imagenUrl || '';

        if (producto._tipo === 'celular') {
            const selectSubcatCelular = document.getElementById('formSubcategoriaCelular');
            if (selectSubcatCelular) selectSubcatCelular.value = producto.subcategoriaId || '';
            document.getElementById('formModelo').value = producto.modelo || '';
            document.getElementById('formSistemaOperativo').value = producto.sistemaOperativo || '';
            document.getElementById('formAlmacenamientoGB').value = producto.almacenamientoGB || 128;
            document.getElementById('formRamGB').value = producto.ramGB || 8;
            document.getElementById('formProcesador').value = producto.procesador || '';
            document.getElementById('formPantallaPulgadas').value = producto.pantallaPulgadas || 6.5;
            document.getElementById('formBateriaMAh').value = producto.bateriaMAh || 5000;
            document.getElementById('formColorCelular').value = producto.color || '';
            document.getElementById('formEsLibre').checked = producto.esLibre !== false;
        } else if (producto._tipo === 'accesorio') {
            document.getElementById('formSubcategoriaAccesorio').value = producto.subcategoriaId || '';
            const inputMaterial = document.getElementById('formMaterial');
            if (inputMaterial) inputMaterial.value = producto.material || '';
            const inputColorAcc = document.getElementById('formColorAccesorio');
            if (inputColorAcc) inputColorAcc.value = producto.color || '';
            const inputMarcas = document.getElementById('formMarcasCompatibles');
            if (inputMarcas) {
                inputMarcas.value = Array.isArray(producto.marcasCompatibles) 
                    ? producto.marcasCompatibles.join(', ') 
                    : (producto.marcasCompatibles || '');
            }
            const checkOriginal = document.getElementById('formEsOriginal');
            if (checkOriginal) checkOriginal.checked = producto.esOriginal !== false;
        }
    }

    actualizarCamposTipoForm();
    toggleProductFormModal(true);
}

function prepararEditarProducto(id, tipo) {
    let producto = null;
    if (tipo === 'celular') {
        producto = celularesGlobal.find(p => (p.idProducto || p.id) === id);
    } else {
        producto = accesoriosGlobal.find(p => (p.idProducto || p.id) === id);
    }

    if (producto) {
        void abrirModalFormProducto('editar', producto);
    } else {
        alert('No se encontró la información del producto.');
    }
}

async function guardarProductoAdmin(event) {
    event.preventDefault();
    const token = sessionStorage.getItem('sintaxis_token');
    const errorMsg = document.getElementById('productFormErrorMsg');
    errorMsg.style.display = 'none';

    if (!token) {
        alert('Debe iniciar sesión como ADMIN o EMPLEADO para realizar esta operación.');
        return;
    }

    if (guardarProductoAdmin.enCurso) {
        return;
    }
    guardarProductoAdmin.enCurso = true;

    const submitBtn = document.getElementById('btnSubmitForm');
    const textoOriginalBtn = submitBtn ? submitBtn.textContent : '';
    if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = 'Guardando...';
    }

    const id = document.getElementById('formProductId').value;
    const esEdicion = !!id;
    const tipo = document.getElementById('formTipoProducto').value;

    const nombre = document.getElementById('formNombre').value.trim();
    const marca = document.getElementById('formMarca').value.trim();
    const descripcion = document.getElementById('formDescripcion').value.trim();
    const precio = Number.parseFloat(document.getElementById('formPrecio').value);
    const stock = Number.parseInt(document.getElementById('formStock').value, 10);
    const stockMinimo = Number.parseInt(document.getElementById('formStockMinimo').value, 10);
    const imagenUrl = document.getElementById('formImagenUrl').value.trim();

    let dto = { nombre, marca, descripcion, precio, stock, stockMinimo, imagenUrl };
    let endpoint = '';

    if (tipo === 'celular') {
        endpoint = esEdicion ? `/api/celulares/${id}` : '/api/celulares';
        const subcatCelularVal = document.getElementById('formSubcategoriaCelular')?.value;
        dto.subcategoriaId = subcatCelularVal ? Number.parseInt(subcatCelularVal, 10) : null;
        dto.modelo = document.getElementById('formModelo').value.trim();
        dto.sistemaOperativo = document.getElementById('formSistemaOperativo').value.trim();
        dto.almacenamientoGB = Number.parseInt(document.getElementById('formAlmacenamientoGB').value, 10);
        dto.ramGB = Number.parseInt(document.getElementById('formRamGB').value, 10);
        dto.procesador = document.getElementById('formProcesador').value.trim();
        dto.pantallaPulgadas = Number.parseFloat(document.getElementById('formPantallaPulgadas').value);
        dto.bateriaMAh = Number.parseInt(document.getElementById('formBateriaMAh').value, 10);
        dto.color = document.getElementById('formColorCelular').value.trim();
        dto.esLibre = document.getElementById('formEsLibre').checked;
    } else {
        endpoint = esEdicion ? `/api/accesorios/${id}` : '/api/accesorios';
        const subcatVal = document.getElementById('formSubcategoriaAccesorio')?.value;
        dto.subcategoriaId = subcatVal ? Number.parseInt(subcatVal, 10) : null;
        dto.material = document.getElementById('formMaterial')?.value?.trim() || '';
        dto.color = document.getElementById('formColorAccesorio')?.value?.trim() || '';
        dto.esOriginal = document.getElementById('formEsOriginal')?.checked ?? true;
        
        const rawMarcas = document.getElementById('formMarcasCompatibles')?.value?.trim() || '';
        dto.marcasCompatibles = rawMarcas ? rawMarcas.split(',').map(m => m.trim()).filter(m => m.length > 0) : [];
    }

    try {
        const method = esEdicion ? 'PUT' : 'POST';
        const res = await fetch(endpoint, {
            method: method,
            headers: {
                'Content-Type': 'application/json',
                'Authorization': 'Bearer ' + token
            },
            body: JSON.stringify(dto)
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || `Error al ${esEdicion ? 'actualizar' : 'crear'} el producto. Status: ${res.status}`);
        }

        alert(`¡Producto ${esEdicion ? 'actualizado' : 'creado'} con éxito!`);
        toggleProductFormModal(false);
        await cargarProductos();
        cargarProductosAdmin();
    } catch (err) {
        console.error(err);
        errorMsg.textContent = err.message || 'Ocurrió un error al procesar la solicitud.';
        errorMsg.style.display = 'block';
    } finally {
        guardarProductoAdmin.enCurso = false;
        if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = textoOriginalBtn || 'Guardar Producto';
        }
    }
}

async function eliminarProductoAdmin(id, tipo, nombre) {
    const token = sessionStorage.getItem('sintaxis_token');
    if (!token) {
        alert('Debe iniciar sesión para realizar esta operación.');
        return;
    }

    if (!confirm(`¿Está seguro de que desea eliminar el producto "${nombre}" (ID: ${id})?\nEsta acción realizará un borrado lógico.`)) {
        return;
    }

    const endpoint = tipo === 'celular' ? `/api/celulares/${id}` : `/api/accesorios/${id}`;

    try {
        const res = await fetch(endpoint, {
            method: 'DELETE',
            headers: {
                'Authorization': 'Bearer ' + token
            }
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || `No se pudo eliminar el producto. Status: ${res.status}`);
        }

        alert(`Producto "${nombre}" eliminado con éxito.`);
        await cargarProductos();
        cargarProductosAdmin();
    } catch (err) {
        console.error(err);
        alert(err.message || 'Error al eliminar el producto.');
    }
}

// --- Funciones para Gestión Dinámica de Subcategorías ---
let subcategoriasGlobal = [];

async function cargarSubcategorias() {
    try {
        const res = await fetch('/api/subcategorias');
        if (res.ok) {
            const data = await res.json();
            subcategoriasGlobal = Array.isArray(data) ? data : (data.content || []);
        } else {
            subcategoriasGlobal = [];
        }
    } catch (err) {
        console.error('Error al cargar subcategorías', err);
        subcategoriasGlobal = [];
    }
    poblarSelectSubcategoriasForm();
    renderizarFiltrosSubcategorias();
}

function normalizarTipoSubcategoria(tipo) {
    if (!tipo) return 'ACCESORIO';
    return String(tipo).trim().toUpperCase();
}

function poblarSelectSubcategoriasForm() {
    const configuracion = [
        { id: 'formSubcategoriaAccesorio', tipo: 'ACCESORIO', vacio: '(Sin subcategoría de accesorio)' },
        { id: 'formSubcategoriaCelular', tipo: 'CELULAR', vacio: '(Sin subcategoría de celular)' }
    ];

    configuracion.forEach(({ id, tipo, vacio }) => {
        const select = document.getElementById(id);
        if (!select) return;

        if (typeof document.createElement !== 'function' || typeof select.replaceChildren !== 'function') return;

        select.replaceChildren();
        const opcionVacia = document.createElement('option');
        opcionVacia.value = '';
        opcionVacia.textContent = vacio;
        select.appendChild(opcionVacia);

        (subcategoriasGlobal || [])
            .filter(s => normalizarTipoSubcategoria(s.tipo) === tipo)
            .forEach(s => {
                const idSub = s.idSubcategoria || s.id || '';
                const nombreSub = typeof s === 'string' ? s : (s.nombre || '');
                const opcion = document.createElement('option');
                opcion.value = String(idSub);
                opcion.textContent = nombreSub;
                select.appendChild(opcion);
            });
    });
}

function renderizarFiltrosSubcategorias() {
    const container = document.getElementById('subcategoriaContainer');
    if (!container) return;

    let tipoFiltro = null;
    if (categoriaActiva === 'celulares') tipoFiltro = 'CELULAR';
    else if (categoriaActiva === 'accesorios') tipoFiltro = 'ACCESORIO';

    if (!tipoFiltro) {
        if (typeof container.replaceChildren === 'function') {
            container.replaceChildren();
        }
        return;
    }

    if (typeof document.createElement !== 'function' || typeof container.replaceChildren !== 'function') return;

    const etiqueta = tipoFiltro === 'CELULAR' ? 'Subcategorías Celulares:' : 'Subcategorías Accesorios:';
    container.replaceChildren();

    const etiquetaSpan = document.createElement('span');
    etiquetaSpan.textContent = etiqueta;
    etiquetaSpan.style.fontSize = '0.75rem';
    etiquetaSpan.style.fontWeight = '600';
    etiquetaSpan.style.textTransform = 'uppercase';
    etiquetaSpan.style.color = 'var(--text-secondary)';
    etiquetaSpan.style.marginRight = '0.5rem';
    etiquetaSpan.style.letterSpacing = '0.05em';
    container.appendChild(etiquetaSpan);

    const botonSubcategoria = (nombreSub) => {
        const isActive = subcategoriaActiva === nombreSub;
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = `btn subcat-btn${isActive ? ' active' : ''}`;
        btn.dataset.subcategoria = nombreSub;
        btn.textContent = nombreSub;
        btn.style.padding = '0.35rem 0.75rem';
        btn.style.fontSize = '0.75rem';
        btn.style.background = isActive ? 'var(--accent-cyan)' : 'transparent';
        btn.style.color = isActive ? '#090A0F' : 'var(--text-secondary)';
        btn.style.border = isActive ? 'none' : '1px solid var(--border-color)';
        btn.style.fontWeight = isActive ? '600' : '400';
        return btn;
    };

    container.appendChild(botonSubcategoria('Todas'));

    (subcategoriasGlobal || []).forEach(s => {
        const nombreSub = typeof s === 'string' ? s : (s.nombre || '');
        const tipoSub = normalizarTipoSubcategoria(typeof s === 'string' ? null : s.tipo);
        if (!nombreSub || tipoSub !== tipoFiltro) return;
        container.appendChild(botonSubcategoria(nombreSub));
    });

    // Delegación de eventos: el nombre de la subcategoría NUNCA se interpreta como código JS
    // (evita XSS almacenado a través de nombres manipulados).
    if (!container.dataset.listenerAttached) {
        container.addEventListener('click', (event) => {
            const btn = event.target.closest('.subcat-btn');
            if (!btn) return;
            const nombre = btn.dataset.subcategoria;
            if (typeof nombre === 'string') cambiarSubcategoria(nombre);
        });
        container.dataset.listenerAttached = 'true';
    }
}

// --- Panel de Administración: Editar / Eliminar Subcategorías ---

function contarProductosDeSubcategoria(productos, idSubcategoria) {
    const idNum = Number(idSubcategoria);
    return (productos || []).filter(p => {
        let idSub = Number.NaN;
        if (p.subcategoriaId != null) {
            idSub = Number(p.subcategoriaId);
        } else if (p.subcategoria) {
            idSub = Number(p.subcategoria.idSubcategoria);
        }
        return idSub === idNum;
    }).length;
}

function contarAccesoriosDeSubcategoria(idSubcategoria) {
    return contarProductosDeSubcategoria(accesoriosGlobal, idSubcategoria);
}

function contarCelularesDeSubcategoria(idSubcategoria) {
    return contarProductosDeSubcategoria(celularesGlobal, idSubcategoria);
}

function contarTotalDeSubcategoria(idSubcategoria) {
    return contarAccesoriosDeSubcategoria(idSubcategoria) + contarCelularesDeSubcategoria(idSubcategoria);
}

async function cargarSubcategoriasAdmin() {
    const tbody = document.getElementById('adminSubcategoriaTableBody');
    if (!tbody) return;

    tbody.innerHTML = `<tr><td colspan="5" class="loading">Cargando subcategorías...</td></tr>`;

    try {
        // Endpoint público: no se envía el token para que el listado siga funcionando
        // aunque la sesión haya expirado (las escrituras sí lo requieren).
        const res = await fetch('/api/subcategorias');

        if (!res.ok) throw new Error('No se pudieron cargar las subcategorías.');

        const data = await res.json();
        subcategoriasGlobal = Array.isArray(data) ? data : (data.content || []);
        renderizarTablaSubcategoriasAdmin();
        poblarSelectSubcategoriasForm();
        renderizarFiltrosSubcategorias();
    } catch (err) {
        console.error(err);
        tbody.innerHTML = `<tr><td colspan="5" class="empty-state" style="padding: 2rem 1rem; color: var(--danger-rose);">
            <strong>Error al cargar subcategorías</strong><br><span style="font-size: 0.8rem;">${escapeHtml(err.message || '')}</span>
        </td></tr>`;
    }
}

function renderizarTablaSubcategoriasAdmin() {
    const tbody = document.getElementById('adminSubcategoriaTableBody');
    if (!tbody) return;

    if (!subcategoriasGlobal || subcategoriasGlobal.length === 0) {
        tbody.innerHTML = `<tr><td colspan="5" class="empty-state" style="padding: 3rem 1rem; text-align: center;">
            <strong>No hay subcategorías registradas.</strong>
            <p style="font-size: 0.8rem; color: var(--text-secondary); margin-top: 0.35rem;">Creá la primera con el botón “+ Nueva Subcategoría”.</p>
        </td></tr>`;
        return;
    }

    if (typeof document.createElement !== 'function' || typeof tbody.replaceChildren !== 'function') return;
    tbody.replaceChildren();

    (subcategoriasGlobal || []).forEach(s => {
        const id = Number(s.idSubcategoria || s.id);
        if (!Number.isInteger(id)) return;
        const nombre = s.nombre || '';
        const tipo = normalizarTipoSubcategoria(s.tipo);
        const cantidad = contarTotalDeSubcategoria(id);
        const badgeColor = cantidad > 0 ? 'rgba(56, 189, 248, 0.15)' : 'rgba(148, 163, 184, 0.12)';
        const badgeText = cantidad > 0 ? 'var(--accent-cyan)' : 'var(--text-secondary)';

        const tr = document.createElement('tr');

        const tdId = document.createElement('td');
        tdId.style.padding = '0.8rem 1rem';
        tdId.style.fontFamily = "'JetBrains Mono', monospace";
        tdId.style.color = 'var(--text-secondary)';
        tdId.textContent = `#${id}`;
        tr.appendChild(tdId);

        const tdNombre = document.createElement('td');
        tdNombre.style.padding = '0.8rem 1rem';
        tdNombre.style.fontWeight = '500';
        tdNombre.style.color = 'var(--text-main)';
        tdNombre.textContent = nombre;
        tr.appendChild(tdNombre);

        const tdTipo = document.createElement('td');
        tdTipo.style.padding = '0.8rem 1rem';
        const tipoBadge = document.createElement('span');
        tipoBadge.className = 'badge';
        if (tipo === 'CELULAR') {
            tipoBadge.style.background = 'rgba(99, 102, 241, 0.15)';
            tipoBadge.style.color = '#A5B4FC';
            tipoBadge.style.border = '1px solid rgba(99, 102, 241, 0.35)';
            tipoBadge.textContent = '📱 Celular';
        } else {
            tipoBadge.style.background = 'rgba(236, 72, 153, 0.15)';
            tipoBadge.style.color = '#ec4899';
            tipoBadge.style.border = '1px solid rgba(236, 72, 153, 0.35)';
            tipoBadge.textContent = '🎧 Accesorio';
        }
        tdTipo.appendChild(tipoBadge);
        tr.appendChild(tdTipo);

        const tdCantidad = document.createElement('td');
        tdCantidad.style.padding = '0.8rem 1rem';
        const spanCantidad = document.createElement('span');
        spanCantidad.style.display = 'inline-flex';
        spanCantidad.style.alignItems = 'center';
        spanCantidad.style.gap = '0.35rem';
        spanCantidad.style.fontSize = '0.75rem';
        spanCantidad.style.fontWeight = '600';
        spanCantidad.style.padding = '0.2rem 0.55rem';
        spanCantidad.style.borderRadius = '999px';
        spanCantidad.style.background = badgeColor;
        spanCantidad.style.color = badgeText;
        spanCantidad.textContent = String(cantidad);
        tdCantidad.appendChild(spanCantidad);
        tr.appendChild(tdCantidad);

        const tdAcciones = document.createElement('td');
        tdAcciones.style.padding = '0.8rem 1rem';
        tdAcciones.style.textAlign = 'right';
        tdAcciones.style.whiteSpace = 'nowrap';

        const btnEditar = document.createElement('button');
        btnEditar.type = 'button';
        btnEditar.className = 'btn';
        btnEditar.style.padding = '0.3rem 0.6rem';
        btnEditar.style.fontSize = '0.75rem';
        btnEditar.style.background = 'rgba(56, 189, 248, 0.12)';
        btnEditar.style.color = 'var(--accent-cyan)';
        btnEditar.style.border = '1px solid rgba(56, 189, 248, 0.3)';
        btnEditar.style.marginRight = '0.35rem';
        btnEditar.dataset.action = 'editar-subcategoria';
        btnEditar.dataset.subcategoriaId = String(id);
        btnEditar.textContent = '✏️ Editar';
        tdAcciones.appendChild(btnEditar);

        const btnEliminar = document.createElement('button');
        btnEliminar.type = 'button';
        btnEliminar.className = 'btn btn-delete';
        btnEliminar.style.padding = '0.3rem 0.6rem';
        btnEliminar.style.fontSize = '0.75rem';
        btnEliminar.style.background = 'var(--accent-magenta-soft)';
        btnEliminar.style.color = 'var(--accent-magenta)';
        btnEliminar.style.border = '1px solid var(--accent-magenta-line)';
        btnEliminar.dataset.action = 'eliminar-subcategoria';
        btnEliminar.dataset.subcategoriaId = String(id);
        btnEliminar.textContent = '🗑️ Eliminar';
        tdAcciones.appendChild(btnEliminar);

        tr.appendChild(tdAcciones);
        tbody.appendChild(tr);
    });
}

function toggleSubcategoriaModal(abrir) {
    const modal = document.getElementById('subcategoriaModal');
    const errorMsg = document.getElementById('subcatFormErrorMsg');
    if (errorMsg) {
        errorMsg.style.display = 'none';
        errorMsg.textContent = '';
    }
    if (modal) modal.style.display = abrir ? 'flex' : 'none';
}

function abrirModalNuevaSubcategoria() {
    const form = document.getElementById('subcategoriaForm');
    if (form) form.reset();

    const idInput = document.getElementById('subcatId');
    if (idInput) idInput.value = '';

    const title = document.getElementById('subcatModalTitle');
    if (title) title.innerHTML = '📂 Nueva Subcategoría';

    const hint = document.getElementById('subcatModalHint');
    if (hint) {
        hint.style.display = 'none';
        hint.textContent = '';
    }

    const submitBtn = document.getElementById('subcatSubmitBtn');
    if (submitBtn) submitBtn.textContent = 'Crear Subcategoría';

    const tipoSelect = document.getElementById('subcatTipoInput');
    if (tipoSelect) {
        tipoSelect.value = categoriaActiva === 'celulares' ? 'CELULAR' : 'ACCESORIO';
    }

    toggleSubcategoriaModal(true);
    setTimeout(() => document.getElementById('subcatNombreInput')?.focus(), 50);
}

function abrirModalEditarSubcategoria(id) {
    const sub = (subcategoriasGlobal || []).find(s => Number(s.idSubcategoria || s.id) === Number(id));
    if (!sub) {
        mostrarToast('No se encontró la subcategoría seleccionada.', 'error');
        return;
    }

    const form = document.getElementById('subcategoriaForm');
    if (form) form.reset();

    document.getElementById('subcatId').value = sub.idSubcategoria || sub.id;
    document.getElementById('subcatNombreInput').value = sub.nombre || '';
    const tipoSelect = document.getElementById('subcatTipoInput');
    if (tipoSelect) tipoSelect.value = normalizarTipoSubcategoria(sub.tipo);

    const title = document.getElementById('subcatModalTitle');
    if (title) title.innerHTML = '✏️ Editar Subcategoría';

    const idSubcategoria = sub.idSubcategoria || sub.id;
    const cantidadCelulares = contarCelularesDeSubcategoria(idSubcategoria);
    const cantidadAccesorios = contarAccesoriosDeSubcategoria(idSubcategoria);
    const cantidad = cantidadCelulares + cantidadAccesorios;
    const hint = document.getElementById('subcatModalHint');
    if (hint) {
        if (cantidad > 0) {
            const detalle = [];
            if (cantidadCelulares > 0) detalle.push(`${cantidadCelulares} celular(es)`);
            if (cantidadAccesorios > 0) detalle.push(`${cantidadAccesorios} accesorio(s)`);
            hint.textContent = `Esta subcategoría tiene ${detalle.join(' y ')} asociado(s). Al renombrarla se actualizará la etiqueta de esos productos.`;
        } else {
            hint.textContent = 'Esta subcategoría todavía no tiene productos asociados.';
        }
        hint.style.display = 'block';
    }

    const submitBtn = document.getElementById('subcatSubmitBtn');
    if (submitBtn) submitBtn.textContent = 'Guardar Cambios';

    toggleSubcategoriaModal(true);
    setTimeout(() => document.getElementById('subcatNombreInput')?.focus(), 50);
}

async function guardarSubcategoriaAdmin(event) {
    event.preventDefault();
    const token = sessionStorage.getItem('sintaxis_token');
    const errorMsg = document.getElementById('subcatFormErrorMsg');
    const submitBtn = document.getElementById('subcatSubmitBtn');
    if (errorMsg) errorMsg.style.display = 'none';

    if (!token) {
        mostrarToast('Debe iniciar sesión como ADMIN o EMPLEADO.', 'error');
        return;
    }

    const id = document.getElementById('subcatId')?.value;
    const nombre = (document.getElementById('subcatNombreInput')?.value || '').trim();
    const tipo = normalizarTipoSubcategoria(document.getElementById('subcatTipoInput')?.value);
    if (!nombre) {
        if (errorMsg) {
            errorMsg.textContent = 'El nombre de la subcategoría es obligatorio.';
            errorMsg.style.display = 'block';
        }
        return;
    }

    const esEdicion = !!id;
    if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = 'Guardando...';
    }

    try {
        const res = await fetch(esEdicion ? `/api/subcategorias/${id}` : '/api/subcategorias', {
            method: esEdicion ? 'PUT' : 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': 'Bearer ' + token
            },
            body: JSON.stringify({ nombre, tipo })
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.error || errJson.message || 'No se pudo guardar la subcategoría.');
        }

        toggleSubcategoriaModal(false);
        mostrarToast(esEdicion ? `Subcategoría actualizada a "${escapeHtml(nombre)}".` : `Subcategoría "${escapeHtml(nombre)}" creada con éxito.`);

        await cargarSubcategorias();
        await cargarProductos();
        renderizarTablaSubcategoriasAdmin();
    } catch (err) {
        console.error(err);
        const mensaje = err.message || 'Error al guardar la subcategoría.';
        if (errorMsg) {
            errorMsg.textContent = mensaje;
            errorMsg.style.display = 'block';
        } else {
            mostrarToast(escapeHtml(mensaje), 'error');
        }
    } finally {
        if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = esEdicion ? 'Guardar Cambios' : 'Crear Subcategoría';
        }
    }
}

let subcategoriaPendienteEliminar = null;

function toggleEliminarSubcategoriaModal(abrir) {
    const modal = document.getElementById('subcategoriaDeleteModal');
    const errorMsg = document.getElementById('subcatDeleteErrorMsg');
    const confirmBtn = document.getElementById('subcatDeleteConfirmBtn');

    if (errorMsg) {
        errorMsg.style.display = 'none';
        errorMsg.textContent = '';
    }
    if (confirmBtn) {
        confirmBtn.disabled = false;
        confirmBtn.textContent = 'Eliminar definitivamente';
    }
    if (modal) modal.style.display = abrir ? 'flex' : 'none';

    if (!abrir) subcategoriaPendienteEliminar = null;
}

function eliminarSubcategoriaAdmin(id) {
    const token = sessionStorage.getItem('sintaxis_token');
    if (!token) {
        mostrarToast('Debe iniciar sesión como ADMIN o EMPLEADO.', 'error');
        return;
    }

    const idNum = Number(id);
    if (!Number.isInteger(idNum)) {
        mostrarToast('Subcategoría inválida.', 'error');
        return;
    }

    const sub = (subcategoriasGlobal || []).find(s => Number(s.idSubcategoria || s.id) === idNum);
    const nombre = sub ? sub.nombre : `#${idNum}`;
    const cantidadCelulares = contarCelularesDeSubcategoria(idNum);
    const cantidadAccesorios = contarAccesoriosDeSubcategoria(idNum);
    const cantidad = cantidadCelulares + cantidadAccesorios;

    subcategoriaPendienteEliminar = { id: idNum, nombre, cantidad };

    document.getElementById('subcatDeleteNombre').textContent = `"${nombre}"`;

    const warning = document.getElementById('subcatDeleteWarning');
    if (warning) {
        if (cantidad > 0) {
            const detalle = [];
            if (cantidadCelulares > 0) detalle.push(`${cantidadCelulares} celular(es)`);
            if (cantidadAccesorios > 0) detalle.push(`${cantidadAccesorios} accesorio(s)`);
            warning.textContent = `⚠️ No se puede eliminar: tiene ${detalle.join(' y ')} asociado(s). Reasigne o elimine esos productos primero.`;
            warning.style.display = 'block';
        } else {
            warning.style.display = 'none';
            warning.textContent = '';
        }
    }

    toggleEliminarSubcategoriaModal(true);

    // Bloquea la acción destructiva si todavía hay productos asociados:
    // el backend responde 409 Conflict y el intento resultaría fallido.
    if (cantidad > 0) {
        const confirmBtn = document.getElementById('subcatDeleteConfirmBtn');
        if (confirmBtn) {
            confirmBtn.disabled = true;
            confirmBtn.textContent = 'Reasignar productos primero';
        }
    }
}

async function confirmarEliminacionSubcategoria() {
    const token = sessionStorage.getItem('sintaxis_token');
    const pendiente = subcategoriaPendienteEliminar;
    const errorMsg = document.getElementById('subcatDeleteErrorMsg');
    const confirmBtn = document.getElementById('subcatDeleteConfirmBtn');

    if (!token) {
        mostrarToast('Debe iniciar sesión como ADMIN o EMPLEADO.', 'error');
        return;
    }
    if (!pendiente) return;

    if (confirmBtn) {
        confirmBtn.disabled = true;
        confirmBtn.textContent = 'Eliminando...';
    }

    try {
        const res = await fetch(`/api/subcategorias/${pendiente.id}`, {
            method: 'DELETE',
            headers: { 'Authorization': 'Bearer ' + token }
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.error || errJson.message || 'No se pudo eliminar la subcategoría.');
        }

        toggleEliminarSubcategoriaModal(false);

        // Se muestra el nombre como texto escapado para el toast (se inyecta con innerHTML).
        mostrarToast(`Subcategoría "${escapeHtml(pendiente.nombre)}" eliminada.`);

        if (subcategoriaActiva === pendiente.nombre) {
            subcategoriaActiva = 'Todas';
        }

        await cargarSubcategorias();
        await cargarProductos();
        renderizarTablaSubcategoriasAdmin();
    } catch (err) {
        console.error(err);
        const mensaje = err.message || 'Error al eliminar la subcategoría.';
        if (errorMsg) {
            errorMsg.textContent = mensaje;
            errorMsg.style.display = 'block';
        } else {
            mostrarToast(escapeHtml(mensaje), 'error');
        }
        if (confirmBtn) {
            confirmBtn.disabled = false;
            confirmBtn.textContent = 'Eliminar definitivamente';
        }
    }
}

// --- Gestión de Stock Rápido en Panel Admin ---
function toggleStockModal(abrir) {
    const modal = document.getElementById('stockModal');
    const errorMsg = document.getElementById('stockFormErrorMsg');
    if (errorMsg) {
        errorMsg.style.display = 'none';
        errorMsg.textContent = '';
    }
    if (modal) {
        modal.style.display = abrir ? 'flex' : 'none';
    }
}

function abrirModalAgregarStock(id, tipo, nombre, stockActual) {
    document.getElementById('stockProdId').value = id;
    document.getElementById('stockProdTipo').value = tipo;
    document.getElementById('stockCantidadInput').value = 10;
    document.getElementById('stockProdInfo').innerHTML = `Producto: <strong>${escapeHtml(nombre)}</strong> (Tipo: <span style="color: var(--accent-cyan);">${tipo === 'celular' ? 'Celular' : 'Accesorio'}</span>)<br>Stock actual: <span style="font-family: 'JetBrains Mono', monospace; font-weight: 600; color: var(--accent-cyan);">${Number(stockActual) || 0} unidades</span>`;
    toggleStockModal(true);
}

async function ejecutarAgregarStock(event) {
    event.preventDefault();
    const token = sessionStorage.getItem('sintaxis_token');
    const errorMsg = document.getElementById('stockFormErrorMsg');
    if (errorMsg) errorMsg.style.display = 'none';

    if (!token) {
        alert('Debe iniciar sesión como ADMIN o EMPLEADO.');
        return;
    }

    const id = document.getElementById('stockProdId').value;
    const tipo = document.getElementById('stockProdTipo').value;
    const cantidadAgregar = Number.parseInt(document.getElementById('stockCantidadInput').value, 10);

    if (Number.isNaN(cantidadAgregar) || cantidadAgregar <= 0) {
        if (errorMsg) {
            errorMsg.textContent = 'Por favor ingrese una cantidad válida mayor a 0.';
            errorMsg.style.display = 'block';
        }
        return;
    }

    // Buscar producto actual en memoria para obtener sus datos completos y sumar al stock
    let producto = null;
    if (tipo === 'celular') {
        producto = celularesGlobal.find(p => (p.idProducto || p.id) == id);
    } else {
        producto = accesoriosGlobal.find(p => (p.idProducto || p.id) == id);
    }

    if (!producto) {
        alert('No se encontró el producto en la memoria.');
        return;
    }

    const nuevoStock = (producto.stock || 0) + cantidadAgregar;
    const endpoint = tipo === 'celular' ? `/api/celulares/${id}` : `/api/accesorios/${id}`;

    // Construir DTO con todos los campos requeridos para la actualización PUT
    let dto = {
        nombre: producto.nombre,
        marca: producto.marca,
        descripcion: producto.descripcion,
        precio: producto.precio,
        stock: nuevoStock,
        stockMinimo: producto.stockMinimo !== undefined ? producto.stockMinimo : 5,
        imagenUrl: producto.imagenUrl
    };

    if (tipo === 'celular') {
        dto.modelo = producto.modelo;
        dto.sistemaOperativo = producto.sistemaOperativo;
        dto.almacenamientoGB = producto.almacenamientoGB;
        dto.ramGB = producto.ramGB;
        dto.procesador = producto.procesador;
        dto.pantallaPulgadas = producto.pantallaPulgadas;
        dto.bateriaMAh = producto.bateriaMAh;
        dto.color = producto.color;
        dto.esLibre = producto.esLibre;
    } else {
        dto.subcategoriaId = producto.subcategoriaId || (producto.subcategoria && producto.subcategoria.idSubcategoria);
        dto.material = producto.material;
        dto.color = producto.color;
        dto.esOriginal = producto.esOriginal;
        dto.marcasCompatibles = producto.marcasCompatibles || [];
    }

    try {
        const res = await fetch(endpoint, {
            method: 'PUT',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': 'Bearer ' + token
            },
            body: JSON.stringify(dto)
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || `Error al actualizar el stock. Status: ${res.status}`);
        }

        mostrarToast(`¡Stock actualizado con éxito! Se agregaron ${cantidadAgregar} unidades. Stock total: ${nuevoStock}`, 'success');
        toggleStockModal(false);
        await cargarProductos();
        cargarProductosAdmin();
    } catch (err) {
        console.error(err);
        if (errorMsg) {
            errorMsg.textContent = err.message || 'Error al actualizar el stock.';
            errorMsg.style.display = 'block';
        } else {
            mostrarToast(err.message || 'Error al actualizar el stock.', 'error');
        }
    }
}

// --- Funcionalidad de Recuperación de Contraseña ---
function toggleForgotPasswordModal(abrir) {
    const modal = document.getElementById('forgotPasswordModal');
    if (!modal) return;
    modal.style.display = abrir ? 'flex' : 'none';
    
    // Si se abre, resetear formularios y mensajes
    if (abrir) {
        const forgotForm = document.getElementById('forgotForm');
        const resetForm = document.getElementById('resetForm');
        if (forgotForm) forgotForm.reset();
        if (resetForm) resetForm.reset();
        
        const forgotErr = document.getElementById('forgotErrorMsg');
        const forgotSucc = document.getElementById('forgotSuccessMsg');
        const resetErr = document.getElementById('resetErrorMsg');
        const resetSucc = document.getElementById('resetSuccessMsg');
        
        if (forgotErr) forgotErr.style.display = 'none';
        if (forgotSucc) forgotSucc.style.display = 'none';
        if (resetErr) resetErr.style.display = 'none';
        if (resetSucc) resetSucc.style.display = 'none';
        
        // Mostrar paso 1 por defecto
        if (forgotForm) forgotForm.style.display = 'flex';
        if (resetForm) resetForm.style.display = 'none';
    }
}

function abrirModalForgotPassword() {
    toggleLoginModal(false);
    toggleForgotPasswordModal(true);
}

function alternarModalResetPasswordDirecto() {
    const forgotForm = document.getElementById('forgotForm');
    const resetForm = document.getElementById('resetForm');
    if (!forgotForm || !resetForm) return;

    if (forgotForm.style.display === 'none') {
        forgotForm.style.display = 'flex';
        resetForm.style.display = 'none';
    } else {
        forgotForm.style.display = 'none';
        resetForm.style.display = 'flex';
    }
}

async function ejecutarSolicitudForgotPassword(event) {
    event.preventDefault();
    const email = document.getElementById('forgotEmail').value.trim();
    const errorMsg = document.getElementById('forgotErrorMsg');
    const successMsg = document.getElementById('forgotSuccessMsg');
    
    if (errorMsg) errorMsg.style.display = 'none';
    if (successMsg) successMsg.style.display = 'none';

    try {
        const res = await fetch('/api/auth/forgot-password', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ email })
        });

        // El endpoint devuelve 204 No Content incluso si no existe por seguridad,
        // pero informamos al usuario exitosamente
        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || 'Error al solicitar la recuperación de contraseña.');
        }

        if (successMsg) {
            successMsg.textContent = '¡Código enviado! Revisá tu email e ingresá el código de recuperación para restablecer tu contraseña.';
            successMsg.style.display = 'block';
        }

        const resetEmailInput = document.getElementById('resetEmail');
        if (resetEmailInput) resetEmailInput.value = email;

        // Cambiar automáticamente al formulario de reset para comodidad de prueba
        setTimeout(() => {
            const tokenInput = document.getElementById('resetTokenInput');
            if (tokenInput) tokenInput.focus();
            alternarModalResetPasswordDirecto();
        }, 2000);

    } catch (err) {
        console.error(err);
        if (errorMsg) {
            errorMsg.textContent = err.message || 'Error de conexión.';
            errorMsg.style.display = 'block';
        }
    }
}

async function ejecutarResetPassword(event) {
    event.preventDefault();
    const email = document.getElementById('resetEmail').value.trim();
    const token = document.getElementById('resetTokenInput').value.trim();
    const passwordNueva = document.getElementById('resetPasswordNueva').value;
    const errorMsg = document.getElementById('resetErrorMsg');
    const successMsg = document.getElementById('resetSuccessMsg');

    if (errorMsg) errorMsg.style.display = 'none';
    if (successMsg) successMsg.style.display = 'none';

    if (!validarContrasenaSegura(passwordNueva)) {
        if (errorMsg) {
            errorMsg.textContent = 'La nueva contraseña debe tener al menos 8 caracteres e incluir mayúsculas, minúsculas y números.';
            errorMsg.style.display = 'block';
        }
        return;
    }

    try {
        const res = await fetch('/api/auth/reset-password', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ email, token, passwordNueva })
        });

        if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            throw new Error(errJson.message || 'Token inválido o expirado.');
        }

        if (successMsg) {
            successMsg.textContent = '¡Contraseña restablecida con éxito! Ya puedes iniciar sesión.';
            successMsg.style.display = 'block';
        }

        mostrarToast('¡Contraseña actualizada con éxito!', 'success');

        setTimeout(() => {
            toggleForgotPasswordModal(false);
            toggleLoginModal(true);
        }, 1800);

    } catch (err) {
        console.error(err);
        if (errorMsg) {
            errorMsg.textContent = err.message || 'Error al restablecer la contraseña.';
            errorMsg.style.display = 'block';
        }
    }
}

if (esClienteAutenticado()) {
    actualizarContadorCarrito();
    renderizarCarrito();
} else {
    // Sin sesión válida el carrito en memoria queda vacío, pero el carrito
    // legado no se usa ni se asocia hasta un login real que coincida dueño.
    carrito = [];
    actualizarContadorCarrito();
    renderizarCarrito();
}


// Carga inicial: restaurar la sesión persistida antes de renderizar la UI.
restaurarEstadoAuthAlCargar();
// La página de inicio (landing page) siempre aparece primero al cargar la aplicación
document.addEventListener('DOMContentLoaded', () => {
    restaurarEstadoAuthAlCargar();
    void cargarProductos();
    mostrarLandingPage(true);
    void procesarRetornoPagoMercadoPago();
});
void cargarSubcategorias();

// ==================== GESTIÓN DE INACTIVIDAD (IDLE TIMEOUT - 5 MINUTOS) ====================
let inactivityTimer = null;
let countdownInterval = null;
let remainingSeconds = 30;
let ultimaActividad = Date.now();
const IDLE_TIME_MS = 4 * 60 * 1000 + 30 * 1000; // 4:30 antes de mostrar la advertencia
const COUNTDOWN_TIME_S = 30; // 30 segundos de cuenta regresiva en el modal
const TOTAL_IDLE_TIME_MS = IDLE_TIME_MS + COUNTDOWN_TIME_S * 1000; // 5 minutos exactos
const INACTIVITY_EVENTS = ['mousemove', 'keydown', 'click', 'scroll', 'touchstart', 'input'];

function iniciarTemporizadorInactividad() {
    if (!sessionStorage.getItem('sintaxis_token')) {
        detenerTemporizadorInactividad();
        return;
    }
    reiniciarTemporizadorInactividad();

    INACTIVITY_EVENTS.forEach(evento => {
        window.removeEventListener(evento, registrarActividadUsuario);
        window.addEventListener(evento, registrarActividadUsuario, { passive: true });
    });

    document.removeEventListener('visibilitychange', verificarInactividadAlVolver);
    document.addEventListener('visibilitychange', verificarInactividadAlVolver);
    window.removeEventListener('focus', verificarInactividadAlVolver);
    window.addEventListener('focus', verificarInactividadAlVolver);
}

function registrarActividadUsuario() {
    const modal = document.getElementById('inactivityModal');
    if (modal?.style.display === 'flex') {
        return;
    }

    // Si el navegador estuvo suspendido o el timer se retrasó, no renovar:
    // ya se superaron los 5 minutos reales de inactividad.
    if (Date.now() - ultimaActividad >= TOTAL_IDLE_TIME_MS) {
        void cerrarSesionPorInactividad();
        return;
    }

    reiniciarTemporizadorInactividad();
}

function verificarInactividadAlVolver() {
    if (document.hidden) return;
    if (!sessionStorage.getItem('sintaxis_token')) return;
    if (Date.now() - ultimaActividad >= TOTAL_IDLE_TIME_MS) {
        void cerrarSesionPorInactividad();
    }
}

function reiniciarTemporizadorInactividad() {
    if (!sessionStorage.getItem('sintaxis_token')) return;

    clearTimeout(inactivityTimer);
    clearInterval(countdownInterval);
    ultimaActividad = Date.now();
    // Persiste el vencimiento absoluto para validar la sesión tras recargar,
    // apagar la PC o volver al día siguiente.
    sessionStorage.setItem('sintaxis_sesion_expira', String(ultimaActividad + TOTAL_IDLE_TIME_MS));

    const modal = document.getElementById('inactivityModal');
    if (modal) modal.style.display = 'none';

    inactivityTimer = setTimeout(() => {
        mostrarModalInactividad();
    }, IDLE_TIME_MS);
}

function mostrarModalInactividad() {
    if (!sessionStorage.getItem('sintaxis_token')) return;

    const inactivoMs = Date.now() - ultimaActividad;
    if (inactivoMs >= TOTAL_IDLE_TIME_MS) {
        void cerrarSesionPorInactividad();
        return;
    }

    const modal = document.getElementById('inactivityModal');
    const countdownEl = document.getElementById('inactivityCountdown');
    if (!modal) return;

    remainingSeconds = Math.max(1, Math.ceil((TOTAL_IDLE_TIME_MS - inactivoMs) / 1000));
    if (countdownEl) countdownEl.textContent = remainingSeconds;
    modal.style.display = 'flex';

    clearInterval(countdownInterval);
    countdownInterval = setInterval(() => {
        remainingSeconds--;
        if (countdownEl) countdownEl.textContent = remainingSeconds;

        if (remainingSeconds <= 0) {
            clearInterval(countdownInterval);
            void cerrarSesionPorInactividad();
        }
    }, 1000);
}

function resetInactivityTimer() {
    const modal = document.getElementById('inactivityModal');
    if (modal) modal.style.display = 'none';
    clearInterval(countdownInterval);
    reiniciarTemporizadorInactividad();
    mostrarToast('Sesión extendida por actividad.', 'info');
}

async function cerrarSesionPorInactividad() {
    const token = sessionStorage.getItem('sintaxis_token');
    detenerTemporizadorInactividad();
    if (!token) return;

    vaciarCarrito();
    limpiarAuthLocalStorage();
    cancelarAccionPendiente();
    window.ventasClienteCache = {};
    actualizarUIAuth();

    const adminModal = document.getElementById('adminModal');
    if (adminModal) adminModal.style.display = 'none';
    const perfilModal = document.getElementById('miPerfilModal');
    if (perfilModal) perfilModal.style.display = 'none';

    mostrarToast('⚠️ Sesión cerrada automáticamente por 5 minutos de inactividad.', 'error');

    // Revocar el token en el backend (blacklist) para que no pueda reutilizarse.
    try {
        await fetch('/api/auth/logout', {
            method: 'POST',
            headers: { 'Authorization': 'Bearer ' + token },
            keepalive: true
        });
    } catch (e) {
        console.error('No se pudo invalidar el token en el servidor', e);
    }
    if (typeof cargarProductos === 'function') {
        await cargarProductos();
    }
}

function detenerTemporizadorInactividad() {
    clearTimeout(inactivityTimer);
    inactivityTimer = null;
    clearInterval(countdownInterval);
    countdownInterval = null;

    INACTIVITY_EVENTS.forEach(evento => window.removeEventListener(evento, registrarActividadUsuario));
    document.removeEventListener('visibilitychange', verificarInactividadAlVolver);
    window.removeEventListener('focus', verificarInactividadAlVolver);

    const modal = document.getElementById('inactivityModal');
    if (modal) modal.style.display = 'none';
}
// ==================== FIN GESTIÓN DE INACTIVIDAD ====================

// ==================== MANEJO GLOBAL DE TOKEN EXPIRADO (401) ====================
let sesionExpiradaNotificada = false;

function manejarSesionExpirada() {
    if (sesionExpiradaNotificada) return;
    if (!sessionStorage.getItem('sintaxis_token')) return;

    sesionExpiradaNotificada = true;
    limpiarSesionLocal();
    mostrarToast('⚠️ Tu sesión expiró. Iniciá sesión nuevamente.', 'error');
    setTimeout(() => { sesionExpiradaNotificada = false; }, 2000);
}

(function instalarInterceptor401() {
    if (typeof window.fetch !== 'function') return;

    const fetchOriginal = window.fetch.bind(window);
    window.fetch = async function(input, init) {
        const response = await fetchOriginal(input, init);
        if (response.status === 401) {
            const url = typeof input === 'string' ? input : input?.url || '';
            const esEndpointAuth = /\/api\/auth\/(login|register|forgot-password|reset-password|logout)(\?|$)/.test(url);
            if (!esEndpointAuth) {
                manejarSesionExpirada();
            }
        }
        return response;
    };
})();
// ==================== FIN MANEJO GLOBAL 401 ====================

// Si ya hay una sesión activa al cargar la página, iniciamos el control de inactividad
if (sessionStorage.getItem('sintaxis_token')) {
    iniciarTemporizadorInactividad();
}
// --- Punto 2: Detalle Rápido / Vista Modal del Producto ---
// La vista de detalle es pública: cualquier visitante puede abrirla.
// La regla de negocio login-before-cart se aplica únicamente al agregar al carrito.
const IMAGEN_PRODUCTO_FALLBACK = 'https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=600&auto=format&fit=crop&q=80';
let detalleGaleriaActual = { imagenes: [], indice: 0, zoomFijado: false };
let detalleProductoActual = null;

function normalizarUrlImagenProducto(url) {
    if (!url) return '';
    let valor = String(url).trim();
    if (!valor) return '';
    // Compatibilidad con URLs antiguas que apuntaban al endpoint de productos.
    valor = valor.replace('/api/productos/', '/api/imagenes/');
    return valor;
}

/**
 * Obtiene todas las imágenes disponibles de un producto.
 * El backend actual expone `imagenUrl`; si en el futuro devuelve arreglos
 * (`imagenes`, `imagenesUrls`, `galeria`), la galería los aprovecha sin cambios.
 */
function obtenerImagenesProducto(p) {
    const candidatas = [];
    const agregar = (valor) => {
        if (!valor) return;
        if (Array.isArray(valor)) {
            valor.forEach(agregar);
            return;
        }
        if (typeof valor === 'object') {
            agregar(valor.url || valor.imagenUrl || valor.src || valor.path);
            return;
        }
        String(valor).split(',').forEach(parte => {
            const url = normalizarUrlImagenProducto(parte);
            if (url) candidatas.push(url);
        });
    };

    agregar(p.imagenUrl);
    ['imagenes', 'imagenesUrl', 'imagenesUrls', 'galeria', 'galeriaImagenes', 'imagenesProducto'].forEach(campo => {
        agregar(p[campo]);
    });

    const unicas = [...new Set(candidatas)];
    return unicas.length > 0 ? unicas : [IMAGEN_PRODUCTO_FALLBACK];
}

function esEntornoTactil() {
    return typeof window.matchMedia === 'function' && window.matchMedia('(hover: none)').matches;
}

function calcularOrigenZoom(frame, clientX, clientY) {
    const rect = frame.getBoundingClientRect();
    if (!rect.width || !rect.height) return '50% 50%';
    const x = Math.min(100, Math.max(0, ((clientX - rect.left) / rect.width) * 100));
    const y = Math.min(100, Math.max(0, ((clientY - rect.top) / rect.height) * 100));
    return `${x}% ${y}%`;
}

function activarZoomDetalle(event) {
    if (esEntornoTactil() || detalleGaleriaActual.zoomFijado) return;
    event.currentTarget.classList.add('zoomed');
}

function moverZoomDetalle(event) {
    if (esEntornoTactil() || detalleGaleriaActual.zoomFijado) return;
    const frame = event.currentTarget;
    const img = frame.querySelector('.detail-main-image');
    if (!img) return;
    frame.classList.add('zoomed');
    img.style.transformOrigin = calcularOrigenZoom(frame, event.clientX, event.clientY);
}

function desactivarZoomDetalle(event) {
    if (esEntornoTactil() || detalleGaleriaActual.zoomFijado) return;
    const frame = event.currentTarget;
    const img = frame.querySelector('.detail-main-image');
    frame.classList.remove('zoomed');
    if (img) img.style.transformOrigin = 'center center';
}

// Tap-to-zoom para móviles/táctiles.
function alternarZoomDetalle(event) {
    if (!esEntornoTactil()) return;
    const frame = event.currentTarget;
    const img = frame.querySelector('.detail-main-image');
    if (!img) return;

    if (detalleGaleriaActual.zoomFijado) {
        detalleGaleriaActual.zoomFijado = false;
        frame.classList.remove('zoomed');
        img.style.transformOrigin = 'center center';
    } else {
        detalleGaleriaActual.zoomFijado = true;
        img.style.transformOrigin = calcularOrigenZoom(
            frame,
            event.clientX || (frame.getBoundingClientRect().left + frame.getBoundingClientRect().width / 2),
            event.clientY || (frame.getBoundingClientRect().top + frame.getBoundingClientRect().height / 2)
        );
        frame.classList.add('zoomed');
    }
}

function seleccionarImagenDetalle(indice) {
    const galeria = detalleGaleriaActual;
    if (!galeria.imagenes[indice]) return;

    galeria.indice = indice;
    galeria.zoomFijado = false;

    const frame = document.getElementById('detailZoomFrame');
    const img = document.getElementById('detailMainImage');
    if (img) {
        delete img.dataset.fallbackApplied;
        img.src = galeria.imagenes[indice];
        img.style.transformOrigin = 'center center';
    }
    if (frame) frame.classList.remove('zoomed');

    const botones = document.querySelectorAll('.detail-thumb');
    botones.forEach((boton, i) => boton.classList.toggle('active', i === indice));

    const contador = document.getElementById('detailImageCounter');
    if (contador) contador.textContent = `${indice + 1} / ${galeria.imagenes.length}`;
}

function abrirModalDetalleProducto(p) {
    const modal = document.getElementById('productDetailModal');
    const content = document.getElementById('detailModalContent');
    const titleEl = document.getElementById('detailModalTitle');
    if (!modal || !content || !p) return;

    const stockActual = p.stock !== undefined ? p.stock : 0;
    const esAgotado = stockActual <= 0;
    const esStockBajo = !esAgotado && esStockCritico(p);

    const imagenes = obtenerImagenesProducto(p);
    detalleGaleriaActual = { imagenes, indice: 0, zoomFijado: false };
    detalleProductoActual = p;

    titleEl.textContent = `🔍 ${p.nombre || 'Detalle del Producto'}`;

    let badgeHtml = '';
    if (p._tipo === 'celular') {
        badgeHtml = `<span class="badge" style="background: rgba(56, 189, 248, 0.15); color: var(--accent-cyan); border-color: rgba(56,189,248,0.3);">Celular</span>`;
        const subCelular = obtenerNombreSubcategoria(p);
        if (subCelular) {
            badgeHtml += ` <span class="badge" style="background: rgba(99, 102, 241, 0.15); color: #A5B4FC; border-color: rgba(99, 102, 241, 0.35);">${escapeHtml(subCelular)}</span>`;
        }
    } else {
        const sub = p.subcategoriaNombre || p.subcategoria || 'Accesorio';
        badgeHtml = `<span class="badge" style="background: rgba(236, 72, 153, 0.15); color: #ec4899; border-color: rgba(236,72,153,0.3);">${escapeHtml(sub)}</span>`;
    }

    if (esAgotado) {
        badgeHtml += ` <span class="badge" style="background: rgba(244, 63, 94, 0.2); color: var(--danger-rose); border-color: rgba(244, 63, 94, 0.4); font-weight: 700;">AGOTADO</span>`;
    } else if (esStockBajo) {
        badgeHtml += ` <span class="badge badge-warning" style="margin-left: 0.25rem;">Stock Bajo (${stockActual} disp.)</span>`;
    } else {
        badgeHtml += ` <span class="badge" style="background: rgba(16, 185, 129, 0.15); color: var(--success-emerald); border-color: rgba(16,185,129,0.3); margin-left: 0.25rem;">Stock Disponible (${stockActual})</span>`;
    }

    let stockEstadoHtml = `<div class="detail-stock disponible"><span>✅</span><span>${stockActual} unidades disponibles</span></div>`;
    if (esAgotado) {
        stockEstadoHtml = `<div class="detail-stock agotado"><span>🚫</span><span>Sin stock por el momento</span></div>`;
    } else if (esStockBajo) {
        stockEstadoHtml = `<div class="detail-stock bajo"><span>⚠️</span><span>¡Últimas ${stockActual} unidades disponibles!</span></div>`;
    }

    // Construir tabla de especificaciones técnicas según sea celular o accesorio
    let specsHtml = '';
    if (p._tipo === 'celular') {
        specsHtml = `
            <div class="detail-specs">
                <div>📱 <strong>Modelo:</strong> ${escapeHtml(p.modelo || 'N/D')}</div>
                <div>🏷️ <strong>Marca:</strong> ${escapeHtml(p.marca || 'N/D')}</div>
                <div>⚙️ <strong>OS:</strong> ${escapeHtml(p.sistemaOperativo || 'Android / iOS')}</div>
                <div>💾 <strong>Almacenamiento:</strong> ${p.almacenamientoGB ? p.almacenamientoGB + ' GB' : 'N/D'}</div>
                <div>⚡ <strong>Memoria RAM:</strong> ${p.ramGB ? p.ramGB + ' GB' : 'N/D'}</div>
                <div>🧠 <strong>Procesador:</strong> ${escapeHtml(p.procesador || 'N/D')}</div>
                <div>📺 <strong>Pantalla:</strong> ${p.pantallaPulgadas ? p.pantallaPulgadas + '"' : 'N/D'}</div>
                <div>🔋 <strong>Batería:</strong> ${p.bateriaMAh ? p.bateriaMAh + ' mAh' : 'N/D'}</div>
                <div>🎨 <strong>Color:</strong> ${escapeHtml(p.color || 'Estándar')}</div>
                <div>🔓 <strong>Libre:</strong> ${p.esLibre !== false ? 'Sí (Liberado)' : 'No'}</div>
            </div>
        `;
    } else {
        const sub = p.subcategoriaNombre || p.subcategoria || 'Accesorio';
        specsHtml = `
            <div class="detail-specs">
                <div>📁 <strong>Subcategoría:</strong> ${escapeHtml(sub)}</div>
                <div>🏷️ <strong>Marca:</strong> ${escapeHtml(p.marca || 'Genérica')}</div>
                <div>🎨 <strong>Color:</strong> ${escapeHtml(p.color || 'Universal')}</div>
                <div>✨ <strong>Original:</strong> ${p.esOriginal !== false ? 'Sí (Original)' : 'Genérico'}</div>
                <div style="grid-column: 1 / -1;">🔗 <strong>Compatibilidad:</strong> ${escapeHtml(Array.isArray(p.marcasCompatibles) ? p.marcasCompatibles.join(', ') : (p.marcasCompatibles || 'Universal para Smartphones'))}</div>
            </div>
        `;
    }

    const thumbnailsHtml = imagenes.length > 1
        ? `<div class="detail-thumbnails" role="tablist" aria-label="Imágenes del producto">
                ${imagenes.map((src, i) => `
                    <button type="button" class="detail-thumb ${i === 0 ? 'active' : ''}" role="tab" aria-selected="${i === 0}" aria-label="Ver imagen ${i + 1}" data-action="detalle-thumb" data-index="${i}">
                        <img src="${escapeHtml(src)}" alt="${escapeHtml(p.nombre)} - imagen ${i + 1}" data-img-fallback="product-detail">
                    </button>
                `).join('')}
            </div>`
        : '';

    const contadorHtml = imagenes.length > 1
        ? `<div id="detailImageCounter" class="detail-image-counter">1 / ${imagenes.length}</div>`
        : '';

    content.innerHTML = `
        <div class="detail-gallery">
            <div id="detailZoomFrame" class="detail-zoom-frame"
                 role="button" tabindex="0"
                 aria-label="Imagen de ${escapeHtml(p.nombre)}. Pasá el mouse o tocá para ampliar.">
                <img id="detailMainImage" class="detail-main-image" src="${escapeHtml(imagenes[0])}" alt="${escapeHtml(p.nombre)}" draggable="false" data-img-fallback="product-detail">
                ${contadorHtml}
                <div class="detail-zoom-hint">🔍 Pasá el mouse para ampliar${esEntornoTactil() ? ' · Tocá para zoom' : ''}</div>
            </div>
            ${thumbnailsHtml}
            <div class="detail-product-id" style="margin-top: 0.75rem; text-align: center;">ID Producto: #${p.idProducto || p.id}</div>
        </div>
        <div class="detail-info">
            <div class="detail-brand">${escapeHtml(p.marca || 'Genérica')}</div>
            <div class="detail-badges">${badgeHtml}</div>
            <h2 class="detail-name">${escapeHtml(p.nombre || 'Producto')}</h2>
            <p class="detail-description">${escapeHtml(p.descripcion || 'Sin descripción detallada disponible.')}</p>
            ${stockEstadoHtml}
            ${specsHtml}

            <div class="detail-purchase">
                <div>
                    <div class="detail-price-label">Precio Final</div>
                    <div class="detail-price">$${Number(p.precio || 0).toLocaleString('es-ES', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}</div>
                </div>
                <div>
                    ${esAgotado
                        ? `<button class="btn btn-secondary detail-add-btn" style="opacity: 0.5; cursor: not-allowed;" disabled>🚫 Agotado</button>`
                        : `<button type="button" class="btn btn-primary detail-add-btn" data-action="agregar-carrito-detalle">🛒 Agregar al carrito</button>`
                    }
                </div>
            </div>
        </div>
    `;

    const zoomFrame = content.querySelector('#detailZoomFrame');
    if (zoomFrame) {
        zoomFrame.addEventListener('mouseenter', activarZoomDetalle);
        zoomFrame.addEventListener('mousemove', moverZoomDetalle);
        zoomFrame.addEventListener('mouseleave', desactivarZoomDetalle);
        zoomFrame.addEventListener('click', alternarZoomDetalle);
    }

    modal.style.display = 'flex';
    document.body.style.overflow = 'hidden';
}

function cerrarModalDetalleProducto() {
    const modal = document.getElementById('productDetailModal');
    if (modal) modal.style.display = 'none';
    const frame = document.getElementById('detailZoomFrame');
    if (frame) frame.classList.remove('zoomed');
    detalleGaleriaActual.zoomFijado = false;
    detalleProductoActual = null;
    document.body.style.overflow = '';
}

function agregarAlCarritoDesdeDetalle(p) {
    agregarAlCarrito(p);
    // Cerrar el detalle deja visible el modal de login o el carrito.
    cerrarModalDetalleProducto();
}

// Cerrar modal al presionar ESC o hacer clic fuera del contenido
window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
        cerrarModalDetalleProducto();
        cerrarReciboVenta();
    }
});

// ==================== DELEGACIÓN DE EVENTOS (CSP script-src 'self') ====================
const IMAGEN_PRODUCTO_FALLBACK_CARD = 'https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=400&auto=format&fit=crop&q=80';

function manejarErrorImagen(event) {
    const img = event.target;
    if (!img?.dataset || img.tagName !== 'IMG') return;
    const tipo = img.dataset.imgFallback;
    if (!tipo) return;
    if (tipo === 'hide') {
        img.style.display = 'none';
        return;
    }
    if (img.dataset.fallbackApplied === 'true') return;
    img.dataset.fallbackApplied = 'true';
    img.src = tipo === 'product-card' ? IMAGEN_PRODUCTO_FALLBACK_CARD : IMAGEN_PRODUCTO_FALLBACK;
}

function resolverIdProductoCarrito(idCrudo) {
    const idBuscado = normalizarIdProducto(idCrudo);
    const item = carrito.find(it => normalizarIdProducto(it.idProducto ?? it.id) === idBuscado);
    return item ? normalizarIdProducto(item.idProducto ?? item.id) : idBuscado;
}

function alternarVisibilidadPassword(input, boton) {
    if (!input || !boton) return;
    const ahoraVisible = input.type === 'password';
    input.type = ahoraVisible ? 'text' : 'password';
    boton.setAttribute('aria-pressed', String(ahoraVisible));
    boton.setAttribute('aria-label', ahoraVisible ? 'Ocultar contraseña' : 'Mostrar contraseña');
    const icono = typeof boton.querySelector === 'function'
        ? boton.querySelector('[aria-hidden="true"]')
        : null;
    if (icono) {
        icono.textContent = ahoraVisible ? '🙈' : '👁';
    }
}

function ejecutarAccionClick(objetivo) {
    const accion = objetivo.dataset.action;
    const tab = objetivo.dataset.tab;

    switch (accion) {
        case 'toggle-password': {
            const input = document.getElementById(objetivo.dataset.passwordTarget);
            alternarVisibilidadPassword(input, objetivo);
            break;
        }
        case 'landing-catalogo':
            irAlCatalogoDesdeLanding(tab || 'todos');
            break;
        case 'landing-login':
            abrirLoginDesdeLanding();
            break;
        case 'landing-registro':
            abrirRegistroDesdeLanding();
            break;
        case 'landing-recuperar':
            abrirRecuperarPasswordDesdeLanding();
            break;
        case 'toast':
            mostrarToast(objetivo.dataset.message || '', objetivo.dataset.type || 'info');
            break;
        case 'mostrar-landing':
            mostrarLandingPage(true);
            break;
        case 'toggle-cart':
            toggleCartDrawer();
            break;
        case 'cambiar-tab':
            cambiarTab(tab || 'todos');
            break;
        case 'finalizar-compra':
            finalizarCompra();
            break;
        case 'toggle-forgot-modal':
            toggleForgotPasswordModal(false);
            break;
        case 'alternar-reset':
            alternarModalResetPasswordDirecto();
            break;
        case 'toggle-login-modal-off':
            toggleLoginModal(false);
            break;
        case 'abrir-forgot-modal':
            abrirModalForgotPassword();
            break;
        case 'abrir-registro-modal':
            abrirModalRegistroPublico();
            break;
        case 'toggle-register-modal-off':
            toggleRegisterModal(false);
            break;
        case 'toggle-user-form-off':
            toggleUserFormModal(false);
            break;
        case 'reset-inactivity':
            resetInactivityTimer();
            break;
        case 'logout-inactivity':
            void cerrarSesionPorInactividad();
            break;
        case 'toggle-admin-off':
            void toggleAdminModal(false);
            break;
        case 'cambiar-admin-tab':
            cambiarAdminTab(tab || 'todos');
            break;
        case 'cerrar-detalle':
            cerrarModalDetalleProducto();
            break;
        case 'toggle-product-form-off':
            toggleProductFormModal(false);
            break;
        case 'toggle-stock-modal-off':
            toggleStockModal(false);
            break;
        case 'cerrar-recibo':
            cerrarReciboVenta();
            break;
        case 'imprimir-recibo':
            imprimirReciboVenta();
            break;
        case 'descargar-recibo':
            descargarReciboVenta();
            break;
        case 'toggle-cliente-form-off':
            toggleClienteFormModal(false);
            break;
        case 'toggle-mis-compras-off':
            toggleMisComprasModal(false);
            break;
        case 'toggle-mi-perfil-off':
            toggleMiPerfilModal(false);
            break;
        case 'toggle-subcategoria-modal-off':
            toggleSubcategoriaModal(false);
            break;
        case 'toggle-eliminar-subcategoria-modal-off':
            toggleEliminarSubcategoriaModal(false);
            break;
        case 'confirmar-eliminar-subcategoria':
            void confirmarEliminacionSubcategoria();
            break;
        case 'limpiar-filtros':
            limpiarFiltrosCatalogo();
            break;
        case 'abrir-detalle-producto': {
            const producto = obtenerProductoPorIdTipo(objetivo.dataset.productId, objetivo.dataset.productTipo);
            if (producto) abrirModalDetalleProducto(producto);
            break;
        }
        case 'agregar-carrito': {
            const producto = obtenerProductoPorIdTipo(objetivo.dataset.productId, objetivo.dataset.productTipo);
            if (producto) agregarAlCarrito(producto);
            break;
        }
        case 'cerrar-carrito-ver-catalogo':
            cerrarCarritoYVerCatalogo();
            break;
        case 'cart-cantidad':
            cambiarCantidad(resolverIdProductoCarrito(objetivo.dataset.id), Number(objetivo.dataset.delta) || 0);
            break;
        case 'cart-eliminar':
            eliminarDelCarrito(resolverIdProductoCarrito(objetivo.dataset.id));
            break;
        case 'actualizar-catalogo':
            void cargarProductos();
            break;
        case 'login-abrir':
            toggleLoginModal(true);
            break;
        case 'cerrar-sesion':
            void cerrarSesion();
            break;
        case 'abrir-perfil':
            void abrirModalMiPerfil();
            break;
        case 'abrir-panel-admin':
            irPanelAdmin();
            break;
        case 'explorar-catalogo':
            irAlCatalogoDesdePerfil();
            break;
        case 'abrir-recibo':
            abrirReciboVenta(normalizarIdDataset(objetivo.dataset.ventaId));
            break;
        case 'editar-usuario':
            void abrirModalEditarUsuario(normalizarIdDataset(objetivo.dataset.userId));
            break;
        case 'eliminar-usuario': {
            const id = normalizarIdDataset(objetivo.dataset.userId);
            const usuario = obtenerUsuarioPorId(id);
            void eliminarUsuarioAdmin(id, usuario ? (usuario.email || '') : '');
            break;
        }
        case 'editar-cliente': {
            const cliente = obtenerClientePorId(objetivo.dataset.clienteId);
            if (cliente) {
                abrirEditarCliente(cliente);
            } else {
                mostrarToast('No se encontró el cliente seleccionado.', 'error');
            }
            break;
        }
        case 'eliminar-cliente': {
            const id = normalizarIdDataset(objetivo.dataset.clienteId);
            const cliente = obtenerClientePorId(id);
            const nombreCompleto = cliente
                ? `${cliente.nombre || ''} ${cliente.apellido || ''}`.trim() || 'Sin Nombre'
                : 'Sin Nombre';
            void eliminarClienteAdmin(id, nombreCompleto);
            break;
        }
        case 'ver-detalle-venta':
            void abrirDetalleVentaAdmin(normalizarIdDataset(objetivo.dataset.ventaId));
            break;
        case 'agregar-stock-producto': {
            const producto = obtenerProductoPorIdTipo(objetivo.dataset.productId, objetivo.dataset.productTipo);
            if (!producto) {
                mostrarToast('No se encontró el producto seleccionado.', 'error');
                break;
            }
            abrirModalAgregarStock(producto.idProducto ?? producto.id, producto._tipo || objetivo.dataset.productTipo, producto.nombre || '', producto.stock ?? 0);
            break;
        }
        case 'editar-producto': {
            const producto = obtenerProductoPorIdTipo(objetivo.dataset.productId, objetivo.dataset.productTipo);
            if (producto) {
                prepararEditarProducto(producto.idProducto ?? producto.id, producto._tipo || objetivo.dataset.productTipo);
            } else {
                mostrarToast('No se encontró la información del producto.', 'error');
            }
            break;
        }
        case 'eliminar-producto': {
            const producto = obtenerProductoPorIdTipo(objetivo.dataset.productId, objetivo.dataset.productTipo);
            if (!producto) {
                mostrarToast('No se encontró el producto seleccionado.', 'error');
                break;
            }
            void eliminarProductoAdmin(producto.idProducto ?? producto.id, producto._tipo || objetivo.dataset.productTipo, producto.nombre || '');
            break;
        }
        case 'editar-subcategoria':
            abrirModalEditarSubcategoria(normalizarIdDataset(objetivo.dataset.subcategoriaId));
            break;
        case 'eliminar-subcategoria':
            eliminarSubcategoriaAdmin(normalizarIdDataset(objetivo.dataset.subcategoriaId));
            break;
        case 'detalle-thumb':
            seleccionarImagenDetalle(Number(objetivo.dataset.index));
            break;
        case 'agregar-carrito-detalle':
            if (detalleProductoActual) agregarAlCarritoDesdeDetalle(detalleProductoActual);
            break;
        default:
            break;
    }
}

function manejarClickDelegado(event) {
    const objetivo = event.target && typeof event.target.closest === 'function'
        ? event.target.closest('[data-action]')
        : null;
    if (!objetivo) return;
    if (objetivo.dataset.selfOnly === 'true' && event.target !== objetivo) return;
    if (objetivo.tagName === 'A' || objetivo.tagName === 'BUTTON') {
        event.preventDefault();
    }
    ejecutarAccionClick(objetivo);
}

function manejarSubmitDelegado(event) {
    const form = event.target && typeof event.target.closest === 'function'
        ? event.target.closest('[data-submit-action]')
        : null;
    if (!form) return;
    event.preventDefault();
    switch (form.dataset.submitAction) {
        case 'solicitud-forgot':
            void ejecutarSolicitudForgotPassword(event);
            break;
        case 'reset-password':
            void ejecutarResetPassword(event);
            break;
        case 'login':
            void ejecutarLogin(event);
            break;
        case 'registro-publico':
            void ejecutarRegistroPublico(event);
            break;
        case 'guardar-usuario-admin':
            void guardarUsuarioAdmin(event);
            break;
        case 'guardar-producto-admin':
            void guardarProductoAdmin(event);
            break;
        case 'agregar-stock':
            void ejecutarAgregarStock(event);
            break;
        case 'guardar-cliente-admin':
            void guardarClienteAdmin(event);
            break;
        case 'guardar-subcategoria-admin':
            void guardarSubcategoriaAdmin(event);
            break;
        case 'cambiar-password':
            void ejecutarCambiarPassword(event);
            break;
        default:
            break;
    }
}

function manejarChangeDelegado(event) {
    const elemento = event.target && typeof event.target.closest === 'function'
        ? event.target.closest('[data-change-action]')
        : null;
    if (!elemento) return;
    switch (elemento.dataset.changeAction) {
        case 'filtrar-productos':
            filtrarProductos();
            break;
        case 'actualizar-campos-tipo':
            actualizarCamposTipoForm();
            break;
        case 'cambiar-estado-venta':
            if (elemento.value) {
                void cambiarEstadoVentaAdmin(normalizarIdDataset(elemento.dataset.ventaId), elemento.value);
            }
            break;
        default:
            break;
    }
}

function manejarInputDelegado(event) {
    const elemento = event.target && typeof event.target.closest === 'function'
        ? event.target.closest('[data-input-action]')
        : null;
    if (!elemento) return;
    switch (elemento.dataset.inputAction) {
        case 'filtrar-productos':
            filtrarProductos();
            break;
        case 'filtrar-productos-admin':
            filtrarProductosAdmin();
            break;
        default:
            break;
    }
}

document.addEventListener('click', manejarClickDelegado);
document.addEventListener('submit', manejarSubmitDelegado);
document.addEventListener('change', manejarChangeDelegado);
document.addEventListener('input', manejarInputDelegado);
document.addEventListener('error', manejarErrorImagen, true);
// ==================== FIN DELEGACIÓN DE EVENTOS ====================
