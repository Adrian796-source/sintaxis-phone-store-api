package com.adrian.sintaxis.dto;

import com.adrian.sintaxis.validation.ValidPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "DTO para restablecer la contraseña mediante token")
public class ResetPasswordDTO {

    @NotBlank(message = "El email es obligatorio")
    @jakarta.validation.constraints.Email(message = "Debe proporcionar un email válido")
    @Schema(description = "Email de la cuenta a recuperar", example = "cliente@sintaxis.com", requiredMode = Schema.RequiredMode.REQUIRED)
    private String email;

    @NotBlank(message = "El código de verificación es obligatorio")
    @Size(min = 64, max = 64, message = "El código de recuperación debe tener exactamente 64 caracteres hexadecimales")
    @Pattern(regexp = "^[0-9a-fA-F]{64}$", message = "El código de recuperación debe tener exactamente 64 caracteres hexadecimales")
    @Schema(description = "Token de recuperación de 64 caracteres hexadecimales", example = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90", requiredMode = Schema.RequiredMode.REQUIRED)
    private String token;

    @NotBlank(message = "La nueva contraseña es obligatoria")
    @ValidPassword
    @Schema(description = "Nueva contraseña (mínimo 8 caracteres, con mayúsculas, minúsculas y números)", example = "nuevaClave123", requiredMode = Schema.RequiredMode.REQUIRED)
    private String passwordNueva;
}
