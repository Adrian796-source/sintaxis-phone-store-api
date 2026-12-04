package com.adrian.sintaxis.exception;

/**
 * Error controlado al comunicarse con Mercado Pago o al procesar una
 * notificación de pago. No expone credenciales ni detalles internos.
 */
public class MercadoPagoIntegrationException extends RuntimeException {

    public MercadoPagoIntegrationException(String message) {
        super(message);
    }

    public MercadoPagoIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
