package com.adrian.sintaxis.dto;

/**
 * Resultado de crear una venta con idempotencia. {@code replay} indica si la
 * petición fue un reintento de una clave ya procesada (se devolvió la venta
 * existente) en lugar de una creación nueva. Permite al controlador responder
 * 200 OK en un reintento y 201 Created en una creación.
 */
public record VentaCreacionResult(VentaResponseDTO venta, boolean replay) {
}
