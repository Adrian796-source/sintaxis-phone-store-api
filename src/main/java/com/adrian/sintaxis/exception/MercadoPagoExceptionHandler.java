package com.adrian.sintaxis.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class MercadoPagoExceptionHandler {

    private static final ZoneId ZONE_ID = ZoneId.of("America/Argentina/Buenos_Aires");

    @ExceptionHandler(MercadoPagoIntegrationException.class)
    public ResponseEntity<Map<String, Object>> handleIntegrationException(MercadoPagoIntegrationException ex) {
        return buildResponse(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    @ExceptionHandler(FirmaWebhookInvalidaException.class)
    public ResponseEntity<Map<String, Object>> handleFirmaInvalidaException(FirmaWebhookInvalidaException ex) {
        return buildResponse(HttpStatus.UNAUTHORIZED, "Firma de webhook inválida");
    }

    @ExceptionHandler(PagoMontoInvalidoException.class)
    public ResponseEntity<Map<String, Object>> handleMontoInvalidoException(PagoMontoInvalidoException ex) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage());
    }

    private ResponseEntity<Map<String, Object>> buildResponse(HttpStatus status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now(ZONE_ID));
        body.put("status", status.value());
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }
}
