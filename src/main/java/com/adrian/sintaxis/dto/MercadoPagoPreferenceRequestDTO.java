package com.adrian.sintaxis.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MercadoPagoPreferenceRequestDTO {
    @NotNull(message = "El ID de la venta es obligatorio")
    private Long idVenta;

    // Campos conservados por compatibilidad. El backend ignora las URLs enviadas
    // por el navegador y usa exclusivamente las configuradas server-side.
    private String backUrlSuccess;
    private String backUrlFailure;
    private String backUrlPending;
}
