package com.adrian.sintaxis.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Se lanza cuando se intenta eliminar una subcategoría que aún tiene
 * productos (celulares o accesorios) asociados. Devuelve 409 Conflict para
 * que el admin reasigne o elimine esos productos antes de borrar la
 * subcategoría, evitando así el 500 por violación de clave foránea.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class SubcategoriaEnUsoException extends RuntimeException {

    public SubcategoriaEnUsoException(String message) {
        super(message);
    }
}
