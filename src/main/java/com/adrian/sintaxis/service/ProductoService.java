package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.ProductoResponseDTO;
import com.adrian.sintaxis.model.Producto;
import com.adrian.sintaxis.repository.ProductoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.adrian.sintaxis.exception.*;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ProductoService implements IProductoService {

    private final ProductoRepository productoRepository;
    private final ImagenStorageService imagenStorageService;

    private static final Logger log = LoggerFactory.getLogger(ProductoService.class);

    // Método de conversión Producto -> ProductoResponseDTO
    private ProductoResponseDTO toDTO(Producto producto) {
        ProductoResponseDTO dto = new ProductoResponseDTO();
        dto.setIdProducto(producto.getIdProducto());
        dto.setNombre(producto.getNombre());
        dto.setDescripcion(producto.getDescripcion());
        dto.setPrecio(producto.getPrecio());
        dto.setStock(producto.getStock());
        dto.setStockMinimo(producto.getStockMinimo());
        dto.setMarca(producto.getMarca());
        dto.setCategoria(producto.getCategoria());
        dto.setFechaAlta(producto.getFechaAlta());
        dto.setActivo(producto.isActivo());
        dto.setImagenUrl(producto.getImagenUrl());
        return dto;
    }

    private List<ProductoResponseDTO> toDTOList(List<Producto> productos) {
        return productos.stream().map(this::toDTO).toList();
    }

    @Override
    public Optional<ProductoResponseDTO> buscarPorId(Long id) {
        return Optional.of(productoRepository.findById(id)
                .map(this::toDTO)
                .orElseThrow(() -> new ProductoNoEncontradoException("Producto no encontrado")));
    }

    @Override
    public List<ProductoResponseDTO> listarTodos() {
        return productoRepository.findAll().stream().map(this::toDTO).toList();
    }

    @SuppressWarnings("Duplicates")
    @Override
    public List<ProductoResponseDTO> buscarPorCategoria(String categoria) {
        return toDTOList(productoRepository.findByCategoria(categoria));
    }

    @SuppressWarnings("Duplicates")
    @Override
    public List<ProductoResponseDTO> buscarPorMarca(String marca) {
        return toDTOList(productoRepository.findByMarca(marca));
    }

    @SuppressWarnings("Duplicates")
    @Override
    public List<ProductoResponseDTO> listarActivos() {
        return toDTOList(productoRepository.findByActivoTrue());
    }

    @SuppressWarnings("Duplicates")
    @Override
    public List<ProductoResponseDTO> listarConStock() {
        return toDTOList(productoRepository.findByStockGreaterThan(0));
    }

    @Override
    public void reducirStock(Long id, int cantidad) {
        if (cantidad <= 0) {
            throw new CantidadInvalidaException("La cantidad debe ser mayor a 0");
        }

        Producto producto = productoRepository.findById(id)
                .orElseThrow(() -> new ProductoNoEncontradoException("Producto no encontrado"));
        producto.reducirStock(cantidad);
        productoRepository.save(producto);
    }

    //####### Aca agrego un metodo para traer las imagenes
    @Override
    public String guardarImagen(MultipartFile imagen) {
        return imagenStorageService.guardarImagen(imagen);
    }

    // 📸 OBTENER IMAGEN - validación y cabeceras seguras en ImagenStorageService
    @Override
    public ResponseEntity<Resource> obtenerImagen(String nombreArchivo) {
        return imagenStorageService.obtenerImagen(nombreArchivo);
    }
}