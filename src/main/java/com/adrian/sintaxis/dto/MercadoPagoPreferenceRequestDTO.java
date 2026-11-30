package com.adrian.sintaxis.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MercadoPagoPreferenceRequestDTO {
    @NotNull(message = "El ID de la venta es obligatorio")
    private Long idVenta;
    private String backUrlSuccess;
    private String backUrlFailure;
    private String backUrlPending;
}
