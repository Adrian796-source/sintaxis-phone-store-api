package com.adrian.sintaxis.service.mercadopago;

/**
 * Valida la autenticidad de las notificaciones enviadas por Mercado Pago.
 */
public interface MercadoPagoSignatureValidator {

    void validar(String xSignature, String xRequestId, String dataId);
}
