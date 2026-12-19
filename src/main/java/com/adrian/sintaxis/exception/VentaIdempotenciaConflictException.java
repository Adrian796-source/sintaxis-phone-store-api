package com.adrian.sintaxis.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Se lanza cuando un checkout concurrente con la misma clave de idempotencia
 * pierde la carrera contra otra petición que ya creó la venta. La transacción
 * se revierte (incluido el decremento de stock) y se responde 409 para que el
 * frontend no intente crear una venta duplicada.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class VentaIdempotenciaConflictException extends RuntimeException {

    public VentaIdempotenciaConflictException(String message) {
        super(message);
    }
}
