package com.adrian.sintaxis.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idUsuario;

    private String nombre;
    private String apellido;

    @Column(unique = true, nullable = false)
    private String email;

    private String password;

    @Enumerated(EnumType.STRING)
    private Rol rol;

    private boolean activo;

    @OneToOne
    @JoinColumn(name = "cliente_id_cliente")
    @JsonIgnore
    private Cliente cliente;

    private String resetToken;
    private LocalDateTime resetTokenExpiry;

    /**
     * Intentos fallidos de verificación del código de recuperación. Se reinicia
     * al emitir un código nuevo y al completar un reset exitoso.
     */
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int resetTokenAttempts = 0;
}
