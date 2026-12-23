package com.adrian.sintaxis.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Error de restablecimiento de contraseña. Se usa un único mensaje genérico
 * para TODOS los fallos (email inexistente, token ausente, expirado, bloqueado
 * o incorrecto) y se mapea a 400 BAD REQUEST para no filtrar si la cuenta
 * existe. No se reutiliza {@link TokenInvalidoException} (que sigue siendo 401)
 * porque esa excepción se usa para tokens JWT de sesión.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class ResetTokenInvalidoException extends RuntimeException {

    public ResetTokenInvalidoException(String message) {
        super(message);
    }
}
