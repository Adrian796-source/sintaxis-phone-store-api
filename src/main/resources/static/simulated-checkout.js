const params = new URLSearchParams(window.location.search);
const idVenta = params.get('venta');
const token = sessionStorage.getItem('sintaxis_token');
const saleIdEl = document.getElementById('saleId');
const errorMsg = document.getElementById('errorMsg');
const approveBtn = document.getElementById('approveBtn');
const rejectBtn = document.getElementById('rejectBtn');

saleIdEl.textContent = idVenta ? '#' + idVenta : 'no informada';

async function leerMensajeError(res) {
    const texto = await res.text().catch(() => '');
    let data = {};
    try {
        data = texto ? JSON.parse(texto) : {};
    } catch (_) {
        // La respuesta no es JSON (por ejemplo, un 403 sin cuerpo).
    }
    const backend = data.error || data.message || (texto && texto.length < 300 ? texto : '');

    if (res.status === 401) {
        return 'Sesión inválida o expirada. Iniciá sesión nuevamente. ' + (backend || '');
    }
    if (res.status === 403) {
        return backend || 'No tenés permiso para simular esta venta. Verificá que la venta pertenezca a tu cuenta.';
    }
    if (res.status === 404) {
        return 'La simulación no está disponible (HTTP 404). Verificá que el backend arranque con el perfil \'dev\' y MP_SIMULATION_ENABLED=true.';
    }
    if (res.status === 503) {
        return backend || 'La simulación está deshabilitada en este entorno.';
    }
    if (backend) {
        return backend;
    }
    return `La simulación falló en el servidor (HTTP ${res.status}).`;
}

async function simular(accion) {
    errorMsg.textContent = '';
    if (!idVenta) {
        errorMsg.textContent = 'No se recibió el ID de venta.';
        return;
    }
    if (!token) {
        errorMsg.textContent = 'No hay sesión de cliente. Iniciá sesión y volvé a intentar.';
        return;
    }

    approveBtn.disabled = true;
    rejectBtn.disabled = true;
    try {
        const res = await fetch(`/api/pagos/simulado/${encodeURIComponent(idVenta)}/${accion}`, {
            method: 'POST',
            headers: { 'Authorization': 'Bearer ' + token }
        });
        if (!res.ok) {
            throw new Error(await leerMensajeError(res));
        }
        const estado = accion === 'aprobar' ? 'success' : 'failure';
        window.location.assign(`/?pago=mercadopago&estado=${estado}&venta=${encodeURIComponent(idVenta)}`);
    } catch (err) {
        errorMsg.textContent = err.message || 'No se pudo simular el pago.';
        approveBtn.disabled = false;
        rejectBtn.disabled = false;
    }
}

approveBtn.addEventListener('click', () => simular('aprobar'));
rejectBtn.addEventListener('click', () => simular('rechazar'));
