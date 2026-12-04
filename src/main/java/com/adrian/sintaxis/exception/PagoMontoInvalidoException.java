package com.adrian.sintaxis.exception;

/**
 * El monto confirmado por Mercado Pago no coincide con el total validado
 * server-side de la venta. La venta no debe marcarse como pagada.
 */
public class PagoMontoInvalidoException extends RuntimeException {

    public PagoMontoInvalidoException(String message) {
        super(message);
    }
}
