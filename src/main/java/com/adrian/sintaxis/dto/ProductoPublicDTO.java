package com.adrian.sintaxis.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Proyección pública genérica de producto (sin campos internos). */
@Getter
@Setter
public class ProductoPublicDTO {
    private Long idProducto;
    private String nombre;
    private String descripcion;
    private Double precio;
    private int stock;
    private String marca;
    private String categoria;
    private LocalDateTime fechaAlta;
    private String imagenUrl;

    public static ProductoPublicDTO from(ProductoResponseDTO dto) {
        if (dto == null) {
            return null;
        }
        ProductoPublicDTO out = new ProductoPublicDTO();
        out.setIdProducto(dto.getIdProducto());
        out.setNombre(dto.getNombre());
        out.setDescripcion(dto.getDescripcion());
        out.setPrecio(dto.getPrecio());
        out.setStock(dto.getStock());
        out.setMarca(dto.getMarca());
        out.setCategoria(dto.getCategoria());
        out.setFechaAlta(dto.getFechaAlta());
        out.setImagenUrl(dto.getImagenUrl());
        return out;
    }
}
