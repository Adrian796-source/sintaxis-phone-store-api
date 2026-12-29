package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.VentaResponseDTO;
import com.adrian.sintaxis.service.MercadoPagoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pagos/simulado")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mercadopago.simulation.enabled", havingValue = "true")
@Profile("dev & !docker & !prod")
@Tag(name = "Simulación local de Mercado Pago",
        description = "Solo disponible con MP_SIMULATION_ENABLED=true y perfil 'dev'. No usar en producción.")
public class SimulatedMercadoPagoController {

    private final MercadoPagoService mercadoPagoService;

    @PostMapping("/{idVenta}/aprobar")
    @Operation(summary = "Simular pago aprobado",
            description = "Marca la venta como Pagada usando la misma máquina de estados del webhook real.")
    public ResponseEntity<VentaResponseDTO> aprobar(@PathVariable Long idVenta) {
        return ResponseEntity.ok(mercadoPagoService.simularPago(idVenta, true));
    }

    @PostMapping("/{idVenta}/rechazar")
    @Operation(summary = "Simular pago rechazado",
            description = "Marca la venta como Rechazada y devuelve el stock reservado.")
    public ResponseEntity<VentaResponseDTO> rechazar(@PathVariable Long idVenta) {
        return ResponseEntity.ok(mercadoPagoService.simularPago(idVenta, false));
    }
}
