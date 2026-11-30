package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.MercadoPagoPreferenceRequestDTO;
import com.adrian.sintaxis.dto.MercadoPagoPreferenceResponseDTO;
import com.adrian.sintaxis.service.MercadoPagoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pagos")
@RequiredArgsConstructor
@Tag(name = "Pagos y Mercado Pago", description = "Endpoints para la integración de pagos y creación de preferencias de Mercado Pago.")
public class MercadoPagoController {

    private final MercadoPagoService mercadoPagoService;

    @PostMapping("/crear-preferencia")
    @Operation(summary = "Crear preferencia de pago en Mercado Pago", description = "Genera un preference_id y un init_point para derivar el cobro de la venta hacia el flujo seguro de Mercado Pago.")
    public ResponseEntity<MercadoPagoPreferenceResponseDTO> crearPreferencia(@Valid @RequestBody MercadoPagoPreferenceRequestDTO dto) {
        MercadoPagoPreferenceResponseDTO response = mercadoPagoService.crearPreferencia(dto);
        return ResponseEntity.ok(response);
    }
}
