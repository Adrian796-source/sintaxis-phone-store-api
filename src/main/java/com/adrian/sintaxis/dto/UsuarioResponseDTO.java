package com.adrian.sintaxis.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "DTO de respuesta para gestión de usuarios")
public class UsuarioResponseDTO {

    @Schema(description = "ID del usuario", example = "1")
    private Long idUsuario;

    @Schema(description = "Nombre del usuario", example = "Juan")
    private String nombre;

    @Schema(description = "Apellido del usuario", example = "Pérez")
    private String apellido;

    @Schema(description = "Email del usuario", example = "juan@email.com")
    private String email;

    @Schema(description = "Rol del usuario", example = "EMPLEADO")
    private String rol;

    @Schema(description = "Estado activo del usuario", example = "true")
    private boolean activo;

    @Schema(description = "ID del cliente asociado (solo si el usuario tiene perfil comercial)", example = "1")
    private Long idCliente;

    @Schema(description = "Teléfono del cliente asociado", example = "+54 9 11 1234-5678")
    private String telefono;

    @Schema(description = "Dirección del cliente asociado", example = "Av. Corrientes 1234, CABA")
    private String direccion;

    /**
     * Constructor histórico de 6 campos. Se conserva para no romper llamadas
     * existentes; los campos de contacto se completan cuando el usuario tiene
     * un perfil comercial (Cliente) asociado.
     */
    public UsuarioResponseDTO(Long idUsuario, String nombre, String apellido,
                              String email, String rol, boolean activo) {
        this.idUsuario = idUsuario;
        this.nombre = nombre;
        this.apellido = apellido;
        this.email = email;
        this.rol = rol;
        this.activo = activo;
    }
}
