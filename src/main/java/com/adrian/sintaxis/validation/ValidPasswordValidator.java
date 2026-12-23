package com.adrian.sintaxis.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Implementación de la política de contraseñas: mínimo 8 caracteres y al menos
 * una mayúscula, una minúscula y un dígito. Un valor {@code null} se considera
 * válido en esta restricción para que {@code @NotBlank} emita el mensaje
 * apropiado (evitando dobles errores de validación).
 */
public class ValidPasswordValidator implements ConstraintValidator<ValidPassword, String> {

    private static final int LONGITUD_MINIMA = 8;

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {
        if (password == null) {
            return true;
        }

        if (password.length() < LONGITUD_MINIMA) {
            return false;
        }

        boolean tieneMayuscula = false;
        boolean tieneMinuscula = false;
        boolean tieneDigito = false;

        for (char c : password.toCharArray()) {
            if (Character.isUpperCase(c)) {
                tieneMayuscula = true;
            } else if (Character.isLowerCase(c)) {
                tieneMinuscula = true;
            } else if (Character.isDigit(c)) {
                tieneDigito = true;
            }

            if (tieneMayuscula && tieneMinuscula && tieneDigito) {
                return true;
            }
        }

        return false;
    }
}
