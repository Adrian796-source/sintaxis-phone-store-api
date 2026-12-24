package com.adrian.sintaxis.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Proyección pública del catálogo de accesorios. Omite campos internos de
 * backoffice (stock mínimo y flag de activo).
 */
@Getter
@Setter
public class AccesorioPublicDTO {
    private Long idProducto;
    private String nombre;
    private String descripcion;
    private Double precio;
    private int stock;
    private String marca;
    private String categoria;
    private LocalDateTime fechaAlta;
    private Long subcategoriaId;
    private String subcategoriaNombre;
    private String tipoAccesorio;
    private String color;
    private String material;
    private boolean esOriginal;
    private List<String> marcasCompatibles;
    private String imagenUrl;

    public static AccesorioPublicDTO from(AccesorioResponseDTO dto) {
        if (dto == null) {
            return null;
        }
        AccesorioPublicDTO out = new AccesorioPublicDTO();
        out.setIdProducto(dto.getIdProducto());
        out.setNombre(dto.getNombre());
        out.setDescripcion(dto.getDescripcion());
        out.setPrecio(dto.getPrecio());
        out.setStock(dto.getStock());
        out.setMarca(dto.getMarca());
        out.setCategoria(dto.getCategoria());
        out.setFechaAlta(dto.getFechaAlta());
        out.setSubcategoriaId(dto.getSubcategoriaId());
        out.setSubcategoriaNombre(dto.getSubcategoriaNombre());
        out.setTipoAccesorio(dto.getTipoAccesorio());
        out.setColor(dto.getColor());
        out.setMaterial(dto.getMaterial());
        out.setEsOriginal(dto.isEsOriginal());
        out.setMarcasCompatibles(dto.getMarcasCompatibles());
        out.setImagenUrl(dto.getImagenUrl());
        return out;
    }
}
