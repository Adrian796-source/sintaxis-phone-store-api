// --- Formateadores de Inputs de Pago (CBU, etc.) ---
function formatearCbu(input) {
    let valor = input.value.replace(/\D/g, '').substring(0, 22);
    input.value = valor;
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
                <button class="btn btn-secondary" style="padding: 0.2rem 0.5rem; font-size: 0.75rem;" onclick="cerrarModalPago()">✕</button>
            </div>
            <p style="color: var(--text-secondary); font-size: 0.875rem; margin-bottom: 1.5rem;">
                Elige cómo deseas abonar tu pedido en Sintaxis Store. Todas las transacciones son seguras.
            </p>
            <div style="display: flex; flex-direction: column; gap: 0.85rem;">
                <button class="btn btn-secondary pay-method-btn" onclick="seleccionarMetodoPago('EFECTIVO')" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">💵</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Efectivo</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Pago al retirar en tienda o contra entrega</div>
                    </div>
                </button>
                <button class="btn btn-secondary pay-method-btn" onclick="seleccionarMetodoPago('MERCADO_PAGO_CREDITO')" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">💳</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Tarjeta de Crédito</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Visa, Mastercard, Amex, en cuotas</div>
                    </div>
                </button>
                <button class="btn btn-secondary pay-method-btn" onclick="seleccionarMetodoPago('MERCADO_PAGO_DEBITO')" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">💳</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Tarjeta de Débito</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Débito inmediato online</div>
                    </div>
                </button>
                <button class="btn btn-secondary pay-method-btn" onclick="seleccionarMetodoPago('MERCADO_PAGO_TRANSFERENCIA')" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
                    <span style="font-size: 1.25rem; margin-right: 0.75rem;">🏦</span>
                    <div style="text-align: left;">
                        <div style="font-weight: 600; color: var(--text-main);">Transferencia Bancaria</div>
                        <div style="font-size: 0.75rem; color: var(--text-secondary);">Acreditación instantánea 24/7 (CVU / Alias)</div>
                    </div>
                </button>
                <button class="btn btn-secondary pay-method-btn" onclick="seleccionarMetodoPago('MERCADO_PAGO_QR')" style="justify-content: flex-start; padding: 1rem; border-color: var(--border-color); background: var(--bg-canvas);">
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

    // Cerrar al hacer clic fuera del contenido
    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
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

    let tituloMetodo = 'Efectivo';
    let iconoMetodo = '💵';
    let descripcionMetodo = 'Pago al retirar en tienda o contra entrega.';
    let formularioHtml = '';

    if (metodo.includes('CREDITO') || metodo.includes('DEBITO') || metodo.includes('TARJETA')) {
        const esDebito = metodo.includes('DEBITO');
        const esCredito = metodo.includes('CREDITO');
        tituloMetodo = esCredito ? 'Tarjeta de Crédito' : (esDebito ? 'Tarjeta de Débito' : 'Tarjeta Bancaria');
        iconoMetodo = '💳';
        descripcionMetodo = 'Vas a ser redirigido al checkout seguro de Mercado Pago para ingresar los datos de tu tarjeta.';
        formularioHtml = `
            <div style="background: rgba(56, 189, 248, 0.08); border: 1px solid rgba(56,189,248,0.35); padding: 1rem; border-radius: var(--radius); margin-bottom: 1rem; font-size: 0.85rem; color: var(--text-main);">
                🔒 Mercado Pago procesa el pago de forma segura. Sintaxis Store nunca recibe ni almacena los datos de tu tarjeta.
            </div>
            <div style="font-size: 0.8rem; color: var(--text-secondary); margin-bottom: 0.85rem;">
                Podrás elegir cuotas, banco y franquicia (Visa, Mastercard, Amex, etc.) dentro del checkout de Mercado Pago.
            </div>
        `;
    } else if (metodo.includes('TRANSFERENCIA')) {
        tituloMetodo = 'Transferencia Bancaria';
        iconoMetodo = '🏦';
        descripcionMetodo = 'Realiza la transferencia desde cualquier banco o billetera virtual hacia nuestras cuentas oficiales.';
        formularioHtml = `
            <div style="background: var(--bg-canvas); border: 1px dashed var(--primary); padding: 1rem; border-radius: var(--radius); margin-bottom: 1rem; font-size: 0.85rem; color: var(--text-main);">
                <div style="margin-bottom: 0.4rem;"><strong>CBU / CVU Destino:</strong> 0000003100012345678901</div>
                <div style="margin-bottom: 0.4rem;"><strong>Alias Destino:</strong> sintaxis.store.banco</div>
                <div style="margin-bottom: 0.4rem;"><strong>Titular:</strong> Sintaxis Phone Store S.A.</div>
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Tu CBU / CVU de Origen (Opcional)</label>
                <input type="text" id="payOrigenCbu" placeholder="0000000000000000000000" maxlength="22" oninput="formatearCbu(this)" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Alias de tu cuenta (Opcional)</label>
                <input type="text" id="payOrigenAlias" placeholder="ej. mi.cuenta.banco" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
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
                <button class="btn btn-secondary" style="padding: 0.2rem 0.5rem; font-size: 0.75rem;" onclick="cerrarModalDetallePago()">✕</button>
            </div>
            <p style="color: var(--text-secondary); font-size: 0.85rem; margin-bottom: 1.25rem;">
                ${descripcionMetodo}
            </p>
            <form id="formDetallePago" onsubmit="confirmarPagoConDatos(event, '${metodo}')" style="display: flex; flex-direction: column; gap: 0.85rem;">
                ${formularioHtml}
                <div style="display: flex; gap: 0.75rem; margin-top: 0.75rem;">
                    <button type="button" class="btn btn-secondary" style="flex: 1;" onclick="cerrarModalDetallePago(); mostrarModalPago();">← Volver</button>
                    <button type="submit" class="btn btn-primary" style="flex: 1;">Confirmar y Pagar</button>
                </div>
            </form>
        </div>
    `;

    document.body.appendChild(modal);

    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
            cerrarModalDetallePago();
        }
    });
}

function cerrarModalDetallePago() {
    const modal = document.getElementById('paymentDetailModal');
    if (modal) {
        modal.remove();
    }
}

function confirmarPagoConDatos(event, metodo) {
    event.preventDefault();
    cerrarModalDetallePago();
    procesarCompraConMetodo(metodo);
}
