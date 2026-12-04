package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.service.mercadopago.MercadoPagoWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
@Tag(name = "Webhooks", description = "Notificaciones server-to-server de Mercado Pago.")
public class MercadoPagoWebhookController {

    private final MercadoPagoWebhookService webhookService;

    @PostMapping("/mercadopago")
    @Operation(summary = "Webhook de Mercado Pago",
            description = "Recibe notificaciones firmadas. La venta solo se marca como pagada "
                    + "después de validar x-signature y consultar el pago server-side.")
    public ResponseEntity<Void> recibirNotificacion(
            @RequestHeader(value = "x-signature", required = false) String xSignature,
            @RequestHeader(value = "x-request-id", required = false) String xRequestId,
            @RequestParam(value = "data.id", required = false) String dataIdQuery,
            @RequestParam(value = "type", required = false) String tipoQuery,
            @RequestBody(required = false) Map<String, Object> body) {

        String dataId = dataIdQuery != null ? dataIdQuery : extraerDataId(body);
        String tipo = tipoQuery != null ? tipoQuery : extraerTipo(body);

        webhookService.procesarNotificacion(xSignature, xRequestId, dataId, tipo);
        return ResponseEntity.ok().build();
    }

    private String extraerDataId(Map<String, Object> body) {
        if (body == null || !(body.get("data") instanceof Map<?, ?> data)) {
            return null;
        }
        Object id = data.get("id");
        return id == null ? null : String.valueOf(id);
    }

    private String extraerTipo(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object tipo = body.get("type");
        if (tipo == null) {
            tipo = body.get("action");
        }
        return tipo == null ? null : String.valueOf(tipo);
    }
}
