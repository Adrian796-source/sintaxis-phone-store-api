package com.adrian.sintaxis.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "subcategorias")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Subcategoria {

    public static final String TIPO_CELULAR = "CELULAR";
    public static final String TIPO_ACCESORIO = "ACCESORIO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idSubcategoria;

    @NotBlank(message = "El nombre de la subcategoría es obligatorio")
    @Column(unique = true, nullable = false)
    private String nombre;

    /**
     * Tipo de producto al que pertenece la subcategoría: CELULAR o ACCESORIO.
     * Se mantiene nullable para no invalidar subcategorías históricas, que se
     * interpretan como ACCESORIO por compatibilidad.
     */
    @Column(length = 20)
    private String tipo;
}
