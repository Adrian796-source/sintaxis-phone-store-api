package com.adrian.sintaxis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "DTO para crear una nueva venta")
public class VentaRequestDTO {

    @Schema(description = "ID del cliente. Para ROLE_CLIENTE es opcional porque el backend usa "
            + "siempre el perfil autenticado. Para ADMIN/EMPLEADO es obligatorio e identifica "
            + "al cliente existente de la venta de backoffice.",
            example = "1",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Long idCliente;

    @NotBlank(message = "El estado es obligatorio")
    @Schema(description = "Estado inicial de la venta. Para pagos online de Mercado Pago "
            + "la tienda envía Pendiente; el webhook firmado confirma el pago.",
            example = "Pendiente",
            allowableValues = {"Pendiente", "Pagada", "Entregada", "Rechazada", "Reembolsada", "Contracargo", "Cancelada"},
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String estado;

    @NotBlank(message = "El método de pago es obligatorio")
    @Schema(description = "Método de pago utilizado",
            example = "MERCADO_PAGO_CREDITO",
            allowableValues = {"EFECTIVO", "TARJETA", "TRANSFERENCIA", "MERCADO_PAGO_CREDITO", "MERCADO_PAGO_DEBITO", "MERCADO_PAGO_TRANSFERENCIA", "MERCADO_PAGO_QR"},
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String metodoPago;

    @Schema(description = "Descuento aplicado a la venta (opcional)",
            example = "10.0",
            defaultValue = "0.0")
    private Double descuento;

    @NotEmpty(message = "La venta debe tener al menos un producto")
    @Valid
    @Schema(description = "Lista de productos incluidos en la venta",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DetalleVentaRequestDTO> detalles;

    @Schema(description = "Clave de idempotencia opcional (requestId). Alternativa al header "
            + "Idempotency-Key. Un reintento con la misma clave devuelve la venta ya creada "
            + "en lugar de duplicarla.",
            example = "a1b2c3d4-...",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String requestId;
}