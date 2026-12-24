package com.adrian.sintaxis.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Proyección pública del catálogo de celulares. Omite campos internos de
 * backoffice (stock mínimo y flag de activo).
 */
@Getter
@Setter
public class CelularPublicDTO {
    private Long idProducto;
    private String nombre;
    private String descripcion;
    private Double precio;
    private int stock;
    private String marca;
    private Long subcategoriaId;
    private String subcategoriaNombre;
    private String categoria;
    private LocalDateTime fechaAlta;
    private String modelo;
    private int almacenamientoGB;
    private int ramGB;
    private String color;
    private String procesador;
    private double pantallaPulgadas;
    private int bateriaMAh;
    private String sistemaOperativo;
    private boolean esLibre;
    private String imagenUrl;

    public static CelularPublicDTO from(CelularResponseDTO dto) {
        if (dto == null) {
            return null;
        }
        CelularPublicDTO out = new CelularPublicDTO();
        out.setIdProducto(dto.getIdProducto());
        out.setNombre(dto.getNombre());
        out.setDescripcion(dto.getDescripcion());
        out.setPrecio(dto.getPrecio());
        out.setStock(dto.getStock());
        out.setMarca(dto.getMarca());
        out.setSubcategoriaId(dto.getSubcategoriaId());
        out.setSubcategoriaNombre(dto.getSubcategoriaNombre());
        out.setCategoria(dto.getCategoria());
        out.setFechaAlta(dto.getFechaAlta());
        out.setModelo(dto.getModelo());
        out.setAlmacenamientoGB(dto.getAlmacenamientoGB());
        out.setRamGB(dto.getRamGB());
        out.setColor(dto.getColor());
        out.setProcesador(dto.getProcesador());
        out.setPantallaPulgadas(dto.getPantallaPulgadas());
        out.setBateriaMAh(dto.getBateriaMAh());
        out.setSistemaOperativo(dto.getSistemaOperativo());
        out.setEsLibre(dto.isEsLibre());
        out.setImagenUrl(dto.getImagenUrl());
        return out;
    }
}
