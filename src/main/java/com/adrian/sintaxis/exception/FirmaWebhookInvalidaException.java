package com.adrian.sintaxis.exception;

/**
 * La firma x-signature de un webhook de Mercado Pago no es válida.
 */
public class FirmaWebhookInvalidaException extends RuntimeException {

    public FirmaWebhookInvalidaException(String message) {
        super(message);
    }

    public FirmaWebhookInvalidaException(String message, Throwable cause) {
        super(message, cause);
    }
}
