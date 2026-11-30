package com.adrian.sintaxis.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class MercadoPagoPreferenceResponseDTO {
    private String preferenceId;
    private String initPoint;
    private String sandboxInitPoint;
    private Long idVenta;
    private Double total;
}
