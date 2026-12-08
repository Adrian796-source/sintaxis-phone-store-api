package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.MercadoPagoPreferenceRequestDTO;
import com.adrian.sintaxis.dto.MercadoPagoPreferenceResponseDTO;
import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.adrian.sintaxis.service.MercadoPagoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/pagos")
@RequiredArgsConstructor
@Tag(name = "Pagos y Mercado Pago", description = "Endpoints para la integración de pagos y creación de preferencias de Mercado Pago.")
public class MercadoPagoController {

    private final MercadoPagoService mercadoPagoService;

    @PostMapping("/crear-preferencia")
    @Operation(summary = "Crear preferencia de pago en Mercado Pago",
            description = "Crea una preferencia real de Checkout Pro con precios validados server-side. "
                    + "Devuelve el init_point para redirigir al checkout seguro de Mercado Pago. "
                    + "La venta solo se marca Pagada cuando el webhook firmado confirma el pago.")
    public ResponseEntity<MercadoPagoPreferenceResponseDTO> crearPreferencia(@Valid @RequestBody MercadoPagoPreferenceRequestDTO dto) {
        try {
            MercadoPagoPreferenceResponseDTO response = mercadoPagoService.crearPreferencia(dto);
            return ResponseEntity.ok(response);
        } catch (MercadoPagoIntegrationException ex) {
            // La venta se creó antes de pedir la preferencia. Si Mercado Pago falla,
            // se cancela para no dejar stock reservado en un pedido huérfano.
            mercadoPagoService.cancelarVentaPorFalloPago(dto.getIdVenta());
            throw ex;
        }
    }

    @GetMapping("/estado")
    @Operation(summary = "Estado de configuración de Mercado Pago",
            description = "Indica si el checkout online está disponible. En desarrollo local "
                    + "puede estar habilitado el modo simulación.")
    public ResponseEntity<Map<String, Object>> estado() {
        return ResponseEntity.ok(Map.of(
                "configurado", mercadoPagoService.estaConfigurado(),
                "simulacion", mercadoPagoService.esSimulacion()));
    }
}
