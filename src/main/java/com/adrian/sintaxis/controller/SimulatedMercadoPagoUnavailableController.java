package com.adrian.sintaxis.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Contraparte del checkout simulado cuando el perfil activo NO es "dev".
 *
 * Sin esto, un backend mal configurado devolvía un 404 opaco y el frontend
 * mostraba "No se pudo simular el pago". Ahora la API explica exactamente qué
 * falta configurar. La simulación real sigue existiendo solo con perfil dev.
 */
@RestController
@RequestMapping("/api/pagos/simulado")
@Profile("!dev")
@Tag(name = "Simulación local de Mercado Pago",
        description = "Diagnóstico cuando la simulación no está habilitada (perfil distinto de dev).")
public class SimulatedMercadoPagoUnavailableController {

    @PostMapping("/{idVenta}/{accion}")
    @Operation(summary = "Simulación no disponible",
            description = "Devuelve un error explícito indicando que se requiere el perfil dev y MP_SIMULATION_ENABLED=true.")
    public ResponseEntity<Map<String, Object>> noDisponible(
            @PathVariable Long idVenta,
            @PathVariable String accion) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        body.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        body.put("error", "La simulación de Mercado Pago no está disponible: "
                + "el backend debe ejecutarse con el perfil 'dev' y MP_SIMULATION_ENABLED=true. "
                + "En producción usá Checkout Pro real.");
        body.put("idVenta", idVenta);
        body.put("accion", accion);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }
}
