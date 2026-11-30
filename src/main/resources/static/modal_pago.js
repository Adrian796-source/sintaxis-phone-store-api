// --- Formateadores de Inputs de Pago (Tarjeta, CBU, etc.) ---
function formatearNumeroTarjeta(input) {
    let valor = input.value.replace(/\D/g, '').substring(0, 16);
    let partes = valor.match(/.{1,4}/g);
    input.value = partes ? partes.join(' ') : '';
}

function formatearCbu(input) {
    let valor = input.value.replace(/\D/g, '').substring(0, 22);
    input.value = valor;
}

function formatearVencimientoTarjeta(input) {
    let valor = input.value.replace(/\D/g, '').substring(0, 4);
    if (valor.length >= 3) {
        input.value = valor.substring(0, 2) + '/' + valor.substring(2);
    } else {
        input.value = valor;
    }
}

// --- Modal de Pago Interactivo (Estilo Kyū) ---
function mostrarModalPago() {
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
        tituloMetodo = metodo.includes('CREDITO') ? 'Tarjeta de Crédito (Pasarela / Banco)' : 'Tarjeta de Débito (Pasarela / Banco)';
        iconoMetodo = '💳';
        descripcionMetodo = 'Ingresa los datos de tu tarjeta de cualquier entidad bancaria y el CBU/CVU de origen.';
        formularioHtml = `
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Entidad / Tipo de Tarjeta</label>
                <select id="payCardBrand" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;">
                    <option value="VISA">Visa</option>
                    <option value="MASTERCARD">Mastercard</option>
                    <option value="AMERICAN_EXPRESS">American Express</option>
                    <option value="CABAL">Cabal</option>
                    <option value="NARANJA">Naranja</option>
                    <option value="MAESTRO">Maestro</option>
                    <option value="OTRA">Otra Entidad</option>
                </select>
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Número de Tarjeta</label>
                <input type="text" id="payCardNumber" placeholder="4509 8200 1234 5678" maxlength="19" oninput="formatearNumeroTarjeta(this)" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            <div style="display: flex; gap: 0.75rem; margin-bottom: 0.85rem;">
                <div style="flex: 1;">
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Vencimiento (MM/AA)</label>
                    <input type="text" id="payCardExpiry" placeholder="MM/AA" maxlength="5" oninput="formatearVencimientoTarjeta(this)" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div style="flex: 1;">
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">CVV / CVC</label>
                    <input type="password" id="payCardCvv" placeholder="123" maxlength="4" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Titular de la Tarjeta</label>
                <input type="text" id="payCardHolder" placeholder="Como figura en la tarjeta" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">CBU / CVU de Origen (22 dígitos - Banco emisor)</label>
                <input type="text" id="payDebitoCbu" placeholder="0000000000000000000000" maxlength="22" oninput="formatearCbu(this)" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Alias Bancario (Opcional)</label>
                <input type="text" id="payDebitoAlias" placeholder="ej. mi.banco.origen" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            ${metodo.includes('CREDITO') ? `
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Cuotas</label>
                <select id="payCardInstallments" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;">
                    <option value="1">1 pago sin interés ($)</option>
                    <option value="3">3 cuotas sin interés</option>
                    <option value="6">6 cuotas fijas</option>
                    <option value="9">9 cuotas fijas</option>
                    <option value="12">12 cuotas (con interés)</option>
                    <option value="18">18 cuotas Plan Ahora (con interés)</option>
                    <option value="24">24 cuotas especiales (con interés)</option>
                </select>
            </div>` : ''}
        `;
    } else if (metodo.includes('TRANSFERENCIA')) {
        tituloMetodo = 'Transferencia Bancaria / CBU / CVU';
        iconoMetodo = '🏦';
        descripcionMetodo = 'Realiza la transferencia desde cualquier banco o billetera virtual hacia nuestras cuentas oficiales.';
        formularioHtml = `
            <div style="background: var(--bg-canvas); border: 1px dashed var(--primary); padding: 1rem; border-radius: var(--radius); margin-bottom: 1rem; font-size: 0.85rem; color: var(--text-main);">
                <div style="margin-bottom: 0.4rem;"><strong>CBU / CVU Destino:</strong> 0000003100012345678901</div>
                <div style="margin-bottom: 0.4rem;"><strong>Alias Destino:</strong> sintaxis.store.banco</div>
                <div style="margin-bottom: 0.4rem;"><strong>Titular:</strong> Sintaxis Phone Store S.A.</div>
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Tu CBU / CVU de Origen (22 dígitos)</label>
                <input type="text" id="payOrigenCbu" placeholder="0000000000000000000000" maxlength="22" oninput="formatearCbu(this)" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Alias de tu cuenta (Opcional)</label>
                <input type="text" id="payOrigenAlias" placeholder="ej. mi.cuenta.banco" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
            <div style="margin-bottom: 0.85rem;">
                <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Nro. de Comprobante / Operación</label>
                <input type="text" id="payTransferRef" placeholder="Ej: 987654321" required style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
            </div>
        `;
    } else if (metodo.includes('QR')) {
        tituloMetodo = 'Billetera Digital / QR';
        iconoMetodo = '📱';
        descripcionMetodo = 'Escanea el código QR desde tu billetera virtual (Mercado Pago, MODO, Ualá, etc.).';
        formularioHtml = `
            <div style="text-align: center; background: #ffffff; padding: 1.25rem; border-radius: var(--radius); margin-bottom: 1rem; width: 180px; margin-left: auto; margin-right: auto;">
                <div style="font-size: 3.5rem; line-height: 1;">📷</div>
                <div style="font-size: 0.75rem; color: #111; font-weight: 600; margin-top: 0.5rem;">Escanea con tu Billetera</div>
            </div>
            <div style="font-size: 0.8rem; color: var(--text-secondary); text-align: center; margin-bottom: 0.85rem;">
                Compatible con Mercado Pago, MODO, Ualá y otras apps QR. Haz clic en confirmar una vez abonado.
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
                    <button type="button" class="btn btn-secondary" style="flex: 1;" onclick="mostrarModalPago()">← Volver</button>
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
    let cardBrand = null;
    const brandSelect = document.getElementById('payCardBrand');
    if (brandSelect) {
        cardBrand = brandSelect.value;
    }
    cerrarModalDetallePago();
    procesarCompraConMetodo(metodo, cardBrand);
}

// --- Modal de Registro Post-Compra para Invitados (Estilo Kyū) ---
function mostrarModalRegistroInvitado(ventaCreada) {
    let modalExistente = document.getElementById('registerGuestModal');
    if (modalExistente) {
        modalExistente.remove();
    }

    const modal = document.createElement('div');
    modal.id = 'registerGuestModal';
    modal.style.cssText = `
        position: fixed;
        top: 0;
        left: 0;
        width: 100vw;
        height: 100vh;
        background: rgba(9, 10, 15, 0.85);
        z-index: 2600;
        display: flex;
        justify-content: center;
        align-items: center;
        backdrop-filter: blur(6px);
        animation: fadeIn 0.2s ease;
    `;

    modal.innerHTML = `
        <div style="background: var(--surface); border: 1px solid var(--border-color); border-radius: var(--radius); padding: 2rem; width: 100%; max-width: 450px; box-shadow: var(--shadow-kyu); position: relative; max-height: 90vh; overflow-y: auto;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 1rem;">
                <h3 style="font-size: 1.25rem; font-weight: 600; color: var(--text-main); display: flex; align-items: center; gap: 0.5rem;">
                    ✨ ¡Guarda tu compra y sé VIP!
                </h3>
                <button class="btn btn-secondary" style="padding: 0.2rem 0.5rem; font-size: 0.75rem;" onclick="cerrarModalRegistroInvitado()">✕</button>
            </div>
            <p style="color: var(--text-secondary); font-size: 0.875rem; margin-bottom: 1.25rem;">
                Tu compra <strong>#${ventaCreada.idVenta || 'N/A'}</strong> fue procesada con éxito. Completa tus datos para crear tu cuenta en Sintaxis Store, sumar puntos y acceder a beneficios exclusivos.
            </p>
            <form id="formRegistroInvitado" onsubmit="enviarRegistroInvitado(event, ${ventaCreada.idVenta})" style="display: flex; flex-direction: column; gap: 0.85rem;">
                <div>
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Nombre</label>
                    <input type="text" id="invitadoNombre" required placeholder="Tu nombre" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div>
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Apellido</label>
                    <input type="text" id="invitadoApellido" required placeholder="Tu apellido" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div>
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Email</label>
                    <input type="email" id="invitadoEmail" required placeholder="tu@email.com" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div>
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Contraseña</label>
                    <input type="password" id="invitadoPassword" required minlength="6" autocomplete="new-password" placeholder="Mínimo 6 caracteres" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div>
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Teléfono</label>
                    <input type="text" id="invitadoTelefono" required placeholder="+54 9 11..." style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div>
                    <label style="display: block; font-size: 0.75rem; color: var(--text-secondary); margin-bottom: 0.3rem;">Dirección</label>
                    <input type="text" id="invitadoDireccion" required placeholder="Av. Corrientes 1234" style="width: 100%; padding: 0.75rem; background: var(--bg-canvas); border: 1px solid var(--border-color); border-radius: var(--radius); color: var(--text-main); font-size: 0.875rem;" />
                </div>
                <div style="display: flex; gap: 0.75rem; margin-top: 0.5rem;">
                    <button type="button" class="btn btn-secondary" style="flex: 1;" onclick="cerrarModalRegistroInvitado()">Omitir</button>
                    <button type="submit" class="btn btn-primary" style="flex: 1;">Crear Cuenta</button>
                </div>
            </form>
        </div>
    `;

    document.body.appendChild(modal);

    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
            cerrarModalRegistroInvitado();
        }
    });
}

function cerrarModalRegistroInvitado() {
    const modal = document.getElementById('registerGuestModal');
    if (modal) {
        modal.remove();
    }
}

async function enviarRegistroInvitado(event, idVenta) {
    event.preventDefault();

    const nombre = document.getElementById('invitadoNombre').value.trim();
    const apellido = document.getElementById('invitadoApellido').value.trim();
    const email = document.getElementById('invitadoEmail').value.trim();
    const password = document.getElementById('invitadoPassword').value.trim();
    const telefono = document.getElementById('invitadoTelefono').value.trim();
    const direccion = document.getElementById('invitadoDireccion').value.trim();

    const payload = {
        nombre,
        apellido,
        email,
        password,
        telefono,
        direccion,
        rol: "CLIENTE"
    };

    try {
        const response = await fetch('/api/auth/register', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify(payload)
        });

        if (!response.ok) {
            const errData = await response.json().catch(() => ({}));
            throw new Error(errData.message || 'Error al registrar la cuenta.');
        }

        const data = await response.json();
        
        // Guardar token y sesión automáticamente
        localStorage.setItem('sintaxis_token', data.token);
        localStorage.setItem('sintaxis_user', data.email);
        localStorage.setItem('sintaxis_role', data.rol || 'ROLE_CLIENTE');
        if (data.idCliente) {
            localStorage.setItem('sintaxis_idCliente', data.idCliente);
        }

        cerrarModalRegistroInvitado();
        alert('🎉 ¡Cuenta creada con éxito! Ya estás registrado y tus puntos están acreditados.');
        
        // Refrescar UI si existe la función
        if (typeof verificarSesion === 'function') {
            verificarSesion();
        }
    } catch (err) {
        console.error(err);
        alert('Error al registrar: ' + err.message);
    }
}
