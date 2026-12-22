package com.adrian.sintaxis.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida que una contraseña cumpla la política de fortaleza mínima del
 * proyecto: al menos 8 caracteres y, como mínimo, una mayúscula, una minúscula
 * y un número. Se aplica a los DTO de cambio y restablecimiento de contraseña
 * para rechazar claves débiles con un 400 antes de llegar a la capa de servicio.
 */
@Documented
@Constraint(validatedBy = ValidPasswordValidator.class)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPassword {

    String message() default "La contraseña debe tener al menos 8 caracteres e incluir mayúsculas, minúsculas y números";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
