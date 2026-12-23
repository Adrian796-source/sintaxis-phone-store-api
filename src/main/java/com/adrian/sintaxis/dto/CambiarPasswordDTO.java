package com.adrian.sintaxis.dto;

import com.adrian.sintaxis.validation.ValidPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "DTO para cambiar la contraseña del usuario")
public class CambiarPasswordDTO {

    @NotBlank(message = "La contraseña actual es obligatoria")
    @Schema(description = "Contraseña actual del usuario",
            example = "oldPassword123",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String passwordActual;

    @NotBlank(message = "La contraseña nueva es obligatoria")
    @ValidPassword
    @Schema(description = "Nueva contraseña (mínimo 8 caracteres, con mayúsculas, minúsculas y números)",
            example = "newPassword456",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String passwordNueva;
}