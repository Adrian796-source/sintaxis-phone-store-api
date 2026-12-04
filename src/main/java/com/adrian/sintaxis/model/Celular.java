package com.adrian.sintaxis.model;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Celular extends Producto
{
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_subcategoria")
    private Subcategoria subcategoria;

    private String modelo;
    private int almacenamientoGB;
    private int ramGB;
    private String color;
    private String procesador;
    private double pantallaPulgadas;
    private int bateriaMAh;
    private String sistemaOperativo;
    private boolean esLibre;


    @Override
    public String mostrarDetalles() {
        String nombreSubcat = (subcategoria != null) ? subcategoria.getNombre() : "Sin subcategoría";
        return String.format("%s - %s (%s) | Subcat: %s | %d GB RAM, %d GB Storage | %s | %d mAh | %s",
                nombre, marca, sistemaOperativo, nombreSubcat, ramGB, almacenamientoGB, procesador,
                bateriaMAh, color);
    }
}
