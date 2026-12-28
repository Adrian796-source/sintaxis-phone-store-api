// --- Resumen económico previo a la confirmación (incluye descuento VIP) ---
function construirResumenPagoHtml() {
    if (typeof calcularResumenCarrito !== 'function' || typeof carrito === 'undefined' || !Array.isArray(carrito)) {
        return '';
    }
    const vip = typeof esClienteVip === 'function' && esClienteVip();
    const resumen = calcularResumenCarrito(carrito, vip);
    if (!resumen.items) return '';

    return `
        <div class="payment-summary" style="background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 0.85rem 1rem; margin-bottom: 1.25rem; font-size: 0.82rem;">
            <div style="display: flex; justify-content: space-between; gap: 1rem; color: var(--text-secondary);">
                <span>Subtotal (${resumen.items} ${resumen.items === 1 ? 'artículo' : 'artículos'})</span>
                <span style="font-family: 'JetBrains Mono', monospace; color: var(--text-main);">${formatearMoneda(resumen.subtotal)}</span>
            </div>
            ${vip ? `
                <div style="display: flex; justify-content: space-between; gap: 1rem; color: var(--accent-gold); margin-top: 0.3rem;">
                    <span>👑 Descuento VIP (10%)</span>
                    <span style="font-family: 'JetBrains Mono', monospace; font-weight: 600; color: var(--accent-gold);">-${formatearMoneda(resumen.descuento)}</span>
                </div>
            ` : ''}
            <div style="display: flex; justify-content: space-between; gap: 1rem; margin-top: 0.55rem; padding-top: 0.55rem; border-top: 1px solid var(--border-color); font-weight: 700; color: var(--text-main);">
                <span>Total</span>
                <span style="font-family: 'JetBrains Mono', monospace; color: var(--accent-gold);">${formatearMoneda(resumen.total)}</span>
            </div>
        </div>
    `;
}

// --- Revisión de compra previa al pago (auditoría) ---
function construirDetalleRevisionHtml() {
    const items = (typeof carrito !== 'undefined' && Array.isArray(carrito)) ? carrito : [];
    const esc = (typeof escapeHtml === 'function') ? escapeHtml : (s => String(s ?? ''));
    if (items.length === 0) {
        return '<div style="color: var(--text-secondary); font-size: 0.85rem;">No hay artículos para revisar.</div>';
    }
    return items.map(item => {
        const nombre = item.nombre || ('Producto #' + (item.idProducto ?? item.id));
        const precio = Number(item.precio || 0);
        const cantidad = Number(item.cantidad || 0);
        const subtotalLinea = precio * cantidad;
        return `
            <div style="display: flex; justify-content: space-between; align-items: flex-start; gap: 0.75rem; padding: 0.5rem 0; border-bottom: 1px solid var(--border-color); font-size: 0.8rem;">
                <div style="flex: 1; color: var(--text-main);">
                    <div>${esc(nombre)}</div>
                    <div style="color: var(--text-secondary); font-size: 0.72rem;">${cantidad} × ${formatearMoneda(precio)}</div>
                </div>
                <span style="font-family: 'JetBrains Mono', monospace; color: var(--text-main);">${formatearMoneda(subtotalLinea)}</span>
            </div>
        `;
    }).join('');
}

function construirResumenRevisionHtml() {
    const vip = typeof esClienteVip === 'function' && esClienteVip();
    const resumen = (typeof calcularResumenCarrito === 'function')
        ? calcularResumenCarrito(carrito, vip)
        : { subtotal: 0, descuento: 0, total: 0, items: 0 };
    const filaDescuento = vip
        ? `<div style="display: flex; justify-content: space-between; gap: 1rem; color: var(--accent-gold); margin-top: 0.35rem;">
            <span>👑 Descuento VIP (10%)</span>
            <span style="font-family: 'JetBrains Mono', monospace; font-weight: 600;">-${formatearMoneda(resumen.descuento)}</span>
        </div>`
        : '';
    return `
        <div style="margin-top: 0.5rem; padding-top: 0.5rem; border-top: 1px solid var(--border-color); font-size: 0.82rem;">
            <div style="display: flex; justify-content: space-between; gap: 1rem; color: var(--text-secondary);">
                <span>Subtotal (${resumen.items} ${resumen.items === 1 ? 'artículo' : 'artículos'})</span>
                <span style="font-family: 'JetBrains Mono', monospace; color: var(--text-main);">${formatearMoneda(resumen.subtotal)}</span>
            </div>
            ${filaDescuento}
            <div style="display: flex; justify-content: space-between; gap: 1rem; margin-top: 0.55rem; padding-top: 0.55rem; border-top: 1px solid var(--border-color); font-weight: 700; color: var(--text-main);">
                <span>Total a Pagar</span>
                <span style="font-family: 'JetBrains Mono', monospace; font-size: 1.05rem; color: var(--accent-gold);">${formatearMoneda(resumen.total)}</span>
            </div>
        </div>
    `;
}

function etiquetaConfirmarRevision(total) {
    return 'Confirmar y pagar ' + formatearMoneda(total);
}

function mostrarRevisionCompra() {
    cerrarRevisionCompra();
    const vip = typeof esClienteVip === 'function' && esClienteVip();
    const resumen = (typeof calcularResumenCarrito === 'function')
        ? calcularResumenCarrito(carrito, vip)
        : { subtotal: 0, descuento: 0, total: 0, items: 0 };

    const modal = document.createElement('div');
    modal.id = 'reviewModal';
    modal.style.cssText = `
        position: fixed;
        top: 0;
        left: 0;
        width: 100vw;
        height: 100vh;
        background: rgba(9, 10, 15, 0.85);
        z-index: 2450;
        display: flex;
        justify-content: center;
        align-items: center;
        backdrop-filter: blur(6px);
        animation: fadeIn 0.2s ease;
    `;

    modal.innerHTML = `
        <div style="background: var(--surface); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 2rem; width: 100%; max-width: 460px; box-shadow: var(--shadow-kyu); position: relative; max-height: 90vh; overflow-y: auto;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 1rem;">
                <h3 style="font-size: 1.2rem; font-weight: 600; color: var(--text-main);">🧾 Revisá tu compra</h3>
                <button type="button" class="btn btn-secondary" data-review-action="volver-editar" style="padding: 0.2rem 0.5rem; font-size: 0.75rem;">✕</button>
            </div>
            <p style="color: var(--text-secondary); font-size: 0.85rem; margin-bottom: 1rem;">
                Verificá productos, cantidades y total antes de continuar con el pago.
            </p>
            <div style="margin-bottom: 0.75rem;">
                ${construirDetalleRevisionHtml()}
            </div>
            ${construirResumenRevisionHtml()}
            <div style="background: rgba(245, 158, 11, 0.08); border: 1px solid rgba(245, 158, 11, 0.3); border-radius: var(--radius); padding: 0.75rem 0.9rem; margin: 1rem 0; font-size: 0.78rem; color: var(--text-secondary); line-height: 1.45;">
                🔒 Este es el monto que se va a cobrar. Si algo no coincide, volvé al carrito y editalo.
            </div>
            <label style="display: flex; align-items: flex-start; gap: 0.5rem; font-size: 0.8rem; color: var(--text-main); margin-bottom: 1rem; cursor: pointer;">
                <input type="checkbox" id="reviewConfirmCheck" style="margin-top: 0.15rem;">
                <span>Confirmo que revisé los productos, cantidades y el total a pagar.</span>
            </label>
            <div style="display: flex; gap: 0.75rem;">
                <button type="button" class="btn btn-secondary" data-review-action="volver-editar" style="flex: 1;">← Volver y editar</button>
                <button type="button" id="reviewConfirmBtn" class="btn btn-primary" data-review-action="confirmar" style="flex: 1;" disabled>${etiquetaConfirmarRevision(resumen.total)}</button>
            </div>
        </div>
    `;

    document.body.appendChild(modal);

    const checkbox = modal.querySelector('#reviewConfirmCheck');
    const confirmBtn = modal.querySelector('#reviewConfirmBtn') || modal.querySelector('[data-review-action="confirmar"]');
    if (checkbox && confirmBtn) {
        confirmBtn.disabled = true;
        checkbox.addEventListener('change', () => {
            confirmBtn.disabled = !checkbox.checked;
        });
    }

    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
            cerrarRevisionCompra();
            return;
        }
        const accion = e.target && typeof e.target.closest === 'function'
            ? e.target.closest('[data-review-action]')
            : null;
        if (!accion || !modal.contains(accion)) return;
        if (accion.dataset.reviewAction === 'volver-editar') {
            cerrarRevisionCompra();
        } else if (accion.dataset.reviewAction === 'confirmar') {
            cerrarRevisionCompra();
            mostrarModalPago();
        }
    });
}

function cerrarRevisionCompra() {
    const modal = document.getElementById('reviewModal');
    if (modal) {
        modal.remove();
    }
}

// --- Modal de Pago Interactivo (Estilo Kyū) ---
function mostrarModalPago() {
    cerrarModalDetallePago();
    let modalExistente = document.getElementById('paymentModal');
    if (modalExistente) {
        modalExistente.remove();
    }

    const modal = document.createElement('div');
    modal.id = 'paymentModal';
    modal.style.cssText = `
        position: fixed;
        top: 0;
        left: 0;
        width: 100vw;
        height: 100vh;
        background: rgba(9, 10, 15, 0.85);
        z-index: 2500;
        display: flex;
        justify-content: center;
        align-items: center;
        backdrop-filter: blur(6px);
        animation: fadeIn 0.2s ease;
    `;

    modal.innerHTML = `
        <div style="background: var(--surface); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 2rem; width: 100%; max-width: 420px; box-shadow: var(--shadow-kyu); position: relative;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 1.5rem;">
                <h3 style="font-size: 1.25rem; font-weight: 600; color: var(--text-main); display: flex; align-items: center; gap: 0.5rem;">
                    💳 Selecciona Método de Pago
                </h3>
                <button type="button" class="btn btn-secondary" data-pay-action="cerrar-pago" style="padding: 0.2rem 0.5rem; font-size: 0.75rem;">✕</button>
            </div>
            <p style="color: var(--text-secondary); font-size: 0.875rem; margin-bottom: 1.25rem;">
                Elige cómo deseas abonar tu pedido en Sintaxis Store. Todas las transacciones son seguras.
            </p>
            ${construirResumenPagoHtml()}
            <div style="display: flex; flex-direction: column; gap: 0.85rem;">
                <button type="button" class="btn btn-secondary pay-method-btn" data-pay-method="EFECTIVO" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">💵</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Efectivo</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Pago al retirar en tienda o contra entrega</div>
                    </div>
                </button>
                <button type="button" class="btn btn-secondary pay-method-btn" data-pay-method="MERCADO_PAGO_CREDITO" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">💳</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Tarjeta de Crédito</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Visa, Mastercard, Amex, en cuotas</div>
                    </div>
                </button>
                <button type="button" class="btn btn-secondary pay-method-btn" data-pay-method="MERCADO_PAGO_DEBITO" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">💳</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Tarjeta de Débito</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Débito inmediato online</div>
                    </div>
                </button>
                <button type="button" class="btn btn-secondary pay-method-btn" data-pay-method="MERCADO_PAGO_TRANSFERENCIA" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">🏦</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Transferencia Bancaria</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Acreditación instantánea 24/7 (CVU / Alias)</div>
                    </div>
                </button>
                <button type="button" class="btn btn-secondary pay-method-btn" data-pay-method="MERCADO_PAGO_QR" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">📱</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Billetera Digital / QR</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Mercado Pago, MODO, Ualá y otras apps</div>
                    </div>
                </button>
            </div>
        </div>
    `;

    document.body.appendChild(modal);

    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
            cerrarModalPago();
            return;
        }
        const accion = e.target && typeof e.target.closest === 'function'
            ? e.target.closest('[data-pay-action], [data-pay-method]')
            : null;
        if (!accion || !modal.contains(accion)) return;
        if (accion.dataset.payMethod) {
            seleccionarMetodoPago(accion.dataset.payMethod);
            return;
        }
        if (accion.dataset.payAction === 'cerrar-pago') {
            cerrarModalPago();
        }
    });
}

function cerrarModalPago() {
    const modal = document.getElementById('paymentModal');
    if (modal) {
        modal.remove();
    }
}

function seleccionarMetodoPago(metodo) {
    cerrarModalPago();
    mostrarModalDetallePago(metodo);
}

function mostrarModalDetallePago(metodo) {
    let modalExistente = document.getElementById('paymentDetailModal');
    if (modalExistente) {
        modalExistente.remove();
    }

    let tituloMetodo;
    let iconoMetodo;
    let descripcionMetodo;
    let formularioHtml = '';

    if (metodo.includes('CREDITO') || metodo.includes('DEBITO') || metodo.includes('TARJETA')) {
        const esDebito = metodo.includes('DEBITO');
        const esCredito = metodo.includes('CREDITO');
        if (esCredito) {
            tituloMetodo = 'Tarjeta de Crédito';
        } else if (esDebito) {
            tituloMetodo = 'Tarjeta de Débito';
        } else {
            tituloMetodo = 'Tarjeta Bancaria';
        }
        iconoMetodo = '💳';
        descripcionMetodo = 'Completa el formulario de simulación y luego continúa al checkout seguro de Mercado Pago.';
        formularioHtml = `
            <div style="background: rgba(245, 158, 11, 0.1); border: 1px solid rgba(245, 158, 11, 0.4); padding: 0.85rem 1rem; border-radius: var(--radius); margin-bottom: 1rem; font-size: 0.8rem; color: #FBBF24; line-height: 1.45;">
                🔒 <strong>No ingreses datos de tarjeta en esta tienda.</strong> El número, vencimiento, CVV y titular se completan únicamente en el checkout seguro de Mercado Pago. Esta tienda nunca los recibe ni los almacena.
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Entidad / Tipo de Tarjeta</label>
                <select id="payCardBrand" autocomplete="off" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;">
                    <option value="VISA">Visa</option>
                    <option value="MASTERCARD">Mastercard</option>
                    <option value="AMERICAN_EXPRESS">American Express</option>
                    <option value="CABAL">Cabal</option>
                    <option value="NARANJA">Naranja</option>
                    <option value="MAESTRO">Maestro</option>
                    <option value="OTRA">Otra Entidad</option>
                </select>
            </div>
            ${esCredito ? `
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Cuotas</label>
                <select id="payCardInstallments" autocomplete="off" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;">
                    <option value="1">1 pago sin interés ($)</option>
                    <option value="3">3 cuotas sin interés</option>
                    <option value="6">6 cuotas fijas</option>
                    <option value="9">9 cuotas fijas</option>
                    <option value="12">12 cuotas (con interés)</option>
                    <option value="18">18 cuotas Plan Ahora (con interés)</option>
                    <option value="24">24 cuotas especiales (con interés)</option>
                </select>
            </div>` : ''}
            <div style="background: rgba(56, 189, 248, 0.08); border: 1px solid rgba(56,189,248,0.35); padding: 1rem; border-radius: var(--radius); margin-bottom: 0.85rem; font-size: 0.8rem; color: var(--text-main); line-height: 1.5;">
                🔒 Al confirmar se abrirá el checkout seguro de Mercado Pago. La franquicia, cuotas y datos reales se eligen únicamente dentro de Mercado Pago.
            </div>
        `;
    } else if (metodo.includes('TRANSFERENCIA')) {
        tituloMetodo = 'Transferencia Bancaria';
        iconoMetodo = '🏦';
        descripcionMetodo = 'Realiza la transferencia desde cualquier banco o billetera virtual hacia nuestras cuentas oficiales.';
        formularioHtml = `
            <div style="background: var(--bg-canvas); border: 1px dashed var(--primary); padding: 1rem; border-radius: var(--radius); margin-bottom: 1rem; font-size: 0.85rem; color: var(--text-main);">
                🏦 Los datos bancarios oficiales (CBU/CVU, alias y titular) se confirman con la tienda al generar la orden. No transferas a cuentas que no hayas verificado por un canal oficial.
            </div>
            <div style="font-size: 0.8rem; color: var(--text-secondary); margin-bottom: 0.85rem;">
                La venta quedará Pendiente hasta que el pago sea acreditado y confirmado por el backoffice.
            </div>
        `;
    } else if (metodo.includes('QR')) {
        tituloMetodo = 'Billetera Digital / QR';
        iconoMetodo = '📱';
        descripcionMetodo = 'Vas a ser redirigido a Mercado Pago para generar y abonar el QR de forma segura.';
        formularioHtml = `
            <div style="background: rgba(56, 189, 248, 0.08); border: 1px solid rgba(56,189,248,0.35); padding: 1rem; border-radius: var(--radius); margin-bottom: 1rem; font-size: 0.85rem; color: var(--text-main);">
                📱 El código QR se genera en Mercado Pago. Podés pagarlo con Mercado Pago, MODO, Ualá u otra billetera compatible.
            </div>
            <div style="font-size: 0.8rem; color: var(--text-secondary); margin-bottom: 0.85rem;">
                La venta quedará Pendiente hasta que Mercado Pago confirme el pago mediante su webhook firmado.
            </div>
        `;
    } else {
        tituloMetodo = 'Efectivo';
        iconoMetodo = '💵';
        descripcionMetodo = 'Abona al retirar en nuestra sucursal o contra entrega a domicilio.';
        formularioHtml = `
            <div style="background: var(--bg-canvas); border: 1px dashed var(--border-color); padding: 1rem; border-radius: var(--radius); text-align: center; color: var(--text-main); font-size: 0.875rem;">
                💵 Pago en efectivo al retirar en tienda o contra entrega. ¡Sin vueltas!
            </div>
        `;
    }

    const modal = document.createElement('div');
    modal.id = 'paymentDetailModal';
    modal.style.cssText = `
        position: fixed;
        top: 0;
        left: 0;
        width: 100vw;
        height: 100vh;
        background: rgba(9, 10, 15, 0.85);
        z-index: 2550;
        display: flex;
        justify-content: center;
        align-items: center;
        backdrop-filter: blur(6px);
        animation: fadeIn 0.2s ease;
    `;

    modal.innerHTML = `
        <div style="background: var(--surface); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 2rem; width: 100%; max-width: 440px; box-shadow: var(--shadow-kyu); position: relative; max-height: 90vh; overflow-y: auto;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 1rem;">
                <h3 style="font-size: 1.2rem; font-weight: 600; color: var(--text-main); display: flex; align-items: center; gap: 0.5rem;">
                    ${iconoMetodo} ${tituloMetodo}
                </h3>
                <button type="button" class="btn btn-secondary" data-pay-action="cerrar-detalle-pago" style="padding: 0.2rem 0.5rem; font-size: 0.75rem;">✕</button>
            </div>
            <p style="color: var(--text-secondary); font-size: 0.85rem; margin-bottom: 1.25rem;">
                ${descripcionMetodo}
            </p>
            ${construirResumenPagoHtml()}
            <form id="formDetallePago" style="display: flex; flex-direction: column; gap: 0.85rem;">
                ${formularioHtml}
                <div style="display: flex; gap: 0.75rem; margin-top: 0.75rem;">
                    <button type="button" class="btn btn-secondary" data-pay-action="volver-pago" style="flex: 1;">← Volver</button>
                    <button type="submit" id="confirmarPagoBtn" class="btn btn-primary" style="flex: 1;">Confirmar y Pagar</button>
                </div>
            </form>
        </div>
    `;

    document.body.appendChild(modal);

    const formDetalle = modal.querySelector('#formDetallePago');
    if (formDetalle) {
        formDetalle.addEventListener('submit', (e) => confirmarPagoConDatos(e, metodo));
    }

    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
            cerrarModalDetallePago();
            return;
        }
        const accion = e.target && typeof e.target.closest === 'function'
            ? e.target.closest('[data-pay-action]')
            : null;
        if (!accion || !modal.contains(accion)) return;
        if (accion.dataset.payAction === 'cerrar-detalle-pago') {
            cerrarModalDetallePago();
        } else if (accion.dataset.payAction === 'volver-pago') {
            cerrarModalDetallePago();
            mostrarModalPago();
        }
    });
}

function cerrarModalDetallePago() {
    const modal = document.getElementById('paymentDetailModal');
    if (modal) {
        modal.remove();
    }
}

async function confirmarPagoConDatos(event, metodo) {
    if (event && typeof event.preventDefault === 'function') {
        event.preventDefault();
    }
    if (confirmarPagoConDatos.enCurso) {
        return;
    }
    confirmarPagoConDatos.enCurso = true;

    const form = typeof event?.target?.querySelector === 'function'
        ? event.target
        : null;
    const submitBtn = event?.submitter
        || (form ? form.querySelector('button[type="submit"]') : null);
    const textoOriginalBtn = submitBtn ? submitBtn.textContent : '';
    if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = 'Procesando...';
    }

    try {
        await procesarCompraConMetodo(metodo);
    } finally {
        confirmarPagoConDatos.enCurso = false;
        if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = textoOriginalBtn || 'Confirmar y Pagar';
        }
        cerrarModalDetallePago();
    }
}
