package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.CelularRequestDTO;
import com.adrian.sintaxis.dto.CelularResponseDTO;
import com.adrian.sintaxis.exception.ResourceNotFoundException;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Subcategoria;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.SubcategoriaRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.adrian.sintaxis.exception.*;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CelularService implements ICelularService {


    // Constante para el mensaje de error de recurso no encontrado
    private static final String CELULAR_NO_ENCONTRADO = "Celular no encontrado con id: ";

    private final CelularRepository celularRepository;
    private final SubcategoriaRepository subcategoriaRepository;
    private final ImagenStorageService imagenStorageService;

    private CelularResponseDTO toDTO(Celular celular) {
        CelularResponseDTO dto = new CelularResponseDTO();
        dto.setIdProducto(celular.getIdProducto());
        dto.setNombre(celular.getNombre());
        dto.setDescripcion(celular.getDescripcion());
        dto.setPrecio(celular.getPrecio());
        dto.setStock(celular.getStock());
        dto.setStockMinimo(celular.getStockMinimo());
        dto.setMarca(celular.getMarca());
        if (celular.getSubcategoria() != null) {
            dto.setSubcategoriaId(celular.getSubcategoria().getIdSubcategoria());
            dto.setSubcategoriaNombre(celular.getSubcategoria().getNombre());
        }
        dto.setCategoria(celular.getCategoria());
        dto.setFechaAlta(celular.getFechaAlta());
        dto.setActivo(celular.isActivo());
        dto.setModelo(celular.getModelo());
        dto.setAlmacenamientoGB(celular.getAlmacenamientoGB());
        dto.setRamGB(celular.getRamGB());
        dto.setColor(celular.getColor());
        dto.setProcesador(celular.getProcesador());
        dto.setPantallaPulgadas(celular.getPantallaPulgadas());
        dto.setBateriaMAh(celular.getBateriaMAh());
        dto.setSistemaOperativo(celular.getSistemaOperativo());
        dto.setEsLibre(celular.isEsLibre());
        dto.setImagenUrl(celular.getImagenUrl());
        return dto;
    }

    private Celular toEntity(CelularRequestDTO dto) {
        Celular celular = new Celular();
        celular.setNombre(dto.getNombre());
        celular.setDescripcion(dto.getDescripcion());
        celular.setPrecio(dto.getPrecio());
        celular.setStock(dto.getStock());
        celular.setStockMinimo(dto.getStockMinimo());
        celular.setMarca(dto.getMarca());
        celular.setSubcategoria(resolverSubcategoria(dto.getSubcategoriaId()));
        celular.setCategoria("Celular");
        celular.setModelo(dto.getModelo());
        celular.setAlmacenamientoGB(dto.getAlmacenamientoGB());
        celular.setRamGB(dto.getRamGB());
        celular.setColor(dto.getColor());
        celular.setProcesador(dto.getProcesador());
        celular.setPantallaPulgadas(dto.getPantallaPulgadas());
        celular.setBateriaMAh(dto.getBateriaMAh());
        celular.setSistemaOperativo(dto.getSistemaOperativo());
        celular.setEsLibre(dto.isEsLibre());

        //  Si el DTO tiene imagenUrl, se la asignamos
        if (dto.getImagenUrl() != null && !dto.getImagenUrl().isEmpty()) {
            celular.setImagenUrl(dto.getImagenUrl());
        }
        return celular;
    }

    private void validarDatos(CelularRequestDTO dto) {
        if (dto.getPrecio() == null || !Double.isFinite(dto.getPrecio()) || dto.getPrecio() <= 0) {
            throw new PrecioInvalidoException("El precio debe ser mayor a 0");
        }
        if (dto.getStock() < 0) {
            throw new ValoresInvalidosException("El stock no puede ser negativo");
        }
        if (dto.getStockMinimo() < 0) {
            throw new ValoresInvalidosException("El stock mínimo no puede ser negativo");
        }
        if (dto.getAlmacenamientoGB() <= 0) {
            throw new ValoresInvalidosException("El almacenamiento debe ser mayor a 0");
        }
        if (dto.getRamGB() <= 0) {
            throw new ValoresInvalidosException("La RAM debe ser mayor a 0");
        }
        if (!Double.isFinite(dto.getPantallaPulgadas()) || dto.getPantallaPulgadas() <= 0) {
            throw new ValoresInvalidosException("El tamaño de pantalla debe ser mayor a 0");
        }
        if (dto.getBateriaMAh() <= 0) {
            throw new ValoresInvalidosException("La batería debe ser mayor a 0");
        }
    }

    // ✅ MÉTODO 1: Guardar CON imagen
    @Override
    public CelularResponseDTO guardar(CelularRequestDTO dto, MultipartFile imagen) {
        validarDatos(dto);

        Celular celular = toEntity(dto);
        celular.setFechaAlta(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        celular.setActivo(true);

        // ✅ GUARDAR LA IMAGEN SI VIENE
        if (imagen != null && !imagen.isEmpty()) {
            String urlImagen = guardarImagen(imagen);
            celular.setImagenUrl(urlImagen);
        }

        return toDTO(celularRepository.save(celular));
    }

    // ✅ MÉTODO 2: Guardar SIN imagen (llama al método con imagen)
    @Override
    public CelularResponseDTO guardar(CelularRequestDTO dto) {
        return guardar(dto, null);  // ← Llama al método con imagen
    }

    // ✅ Método auxiliar para guardar imagen
    private String guardarImagen(MultipartFile imagen) {
        return imagenStorageService.guardarImagen(imagen);
    }


    @Override
    public Optional<CelularResponseDTO> buscarPorId(Long id) {
        return Optional.of(celularRepository.findById(id)
                .map(this::toDTO)
                .orElseThrow(() -> new ResourceNotFoundException(CELULAR_NO_ENCONTRADO + id)));
    }

    @Override
    public Page<CelularResponseDTO> listarTodos(Pageable pageable) {
        // Se descarta el orden recibido (por defecto "nombre") para imponer el
        // orden compuesto: subcategoría ASC + id DESC, con nulos al final.
        Pageable ordenado = pageable.isUnpaged()
                ? Pageable.unpaged()
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return celularRepository.findAllOrderedBySubcategoriaNombre(ordenado).map(this::toDTO);
    }

    @Override
    public CelularResponseDTO actualizar(Long id, CelularRequestDTO dto) {
        Celular existente = celularRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CELULAR_NO_ENCONTRADO + id));

        validarDatos(dto);

        existente.setNombre(dto.getNombre());
        existente.setDescripcion(dto.getDescripcion());
        existente.setPrecio(dto.getPrecio());
        existente.setStock(dto.getStock());
        existente.setStockMinimo(dto.getStockMinimo());
        existente.setSubcategoria(resolverSubcategoria(dto.getSubcategoriaId()));
        existente.setModelo(dto.getModelo());
        existente.setColor(dto.getColor());
        existente.setAlmacenamientoGB(dto.getAlmacenamientoGB());
        existente.setRamGB(dto.getRamGB());
        existente.setProcesador(dto.getProcesador());
        existente.setPantallaPulgadas(dto.getPantallaPulgadas());
        existente.setBateriaMAh(dto.getBateriaMAh());
        existente.setSistemaOperativo(dto.getSistemaOperativo());
        existente.setEsLibre(dto.isEsLibre());
        if (dto.getImagenUrl() != null && !dto.getImagenUrl().isEmpty()) {
            existente.setImagenUrl(dto.getImagenUrl());
        }
        return toDTO(celularRepository.save(existente));
    }

    @Override
    public void eliminar(Long id) {
        Celular celular = celularRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException( CELULAR_NO_ENCONTRADO + id));
        celular.setActivo(false);
        celularRepository.save(celular);
    }

    @Override
    public Page<CelularResponseDTO> buscarConFiltros(String marca, String sistemaOperativo, Long subcategoriaId,
                                                     Double precioMin, Double precioMax, Boolean esLibre,
                                                     Pageable pageable) {
        Specification<Celular> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (marca != null) predicates.add(cb.like(cb.lower(root.get("marca")), "%" + marca.toLowerCase() + "%"));
            if (sistemaOperativo != null) predicates.add(cb.equal(cb.lower(root.get("sistemaOperativo")), sistemaOperativo.toLowerCase()));
            if (subcategoriaId != null) {
                predicates.add(cb.equal(root.get("subcategoria").get("idSubcategoria"), subcategoriaId));
            }
            if (precioMin != null) predicates.add(cb.greaterThanOrEqualTo(root.get("precio"), precioMin));
            if (precioMax != null) predicates.add(cb.lessThanOrEqualTo(root.get("precio"), precioMax));
            if (esLibre != null) predicates.add(cb.equal(root.get("esLibre"), esLibre));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Sort orden = Sort.by(
                Sort.Order.asc("subcategoria.nombre"),
                Sort.Order.desc("idProducto"));
        Pageable ordenado = pageable.isUnpaged()
                ? Pageable.unpaged()
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), orden);
        return celularRepository.findAll(spec, ordenado).map(this::toDTO);
    }

    /**
     * Resuelve la subcategoría de marca de un celular. Se aceptan subcategorías
     * históricas sin tipo; si la subcategoría tiene tipo, debe ser CELULAR.
     */
    private Subcategoria resolverSubcategoria(Long subcategoriaId) {
        if (subcategoriaId == null) {
            return null;
        }
        Subcategoria subcategoria = subcategoriaRepository.findById(subcategoriaId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Subcategoría no encontrada con id: " + subcategoriaId));
        String tipo = subcategoria.getTipo();
        if (tipo != null && !tipo.trim().isEmpty()
                && !Subcategoria.TIPO_CELULAR.equalsIgnoreCase(tipo.trim())) {
            throw new ValoresInvalidosException(
                    "La subcategoría \"" + subcategoria.getNombre() + "\" no pertenece a Celulares");
        }
        return subcategoria;
    }

    @Override
    public CelularResponseDTO reponerStock(Long id, int cantidad) {
        if (cantidad <= 0) throw new CantidadInvalidaException("La cantidad debe ser mayor a 0");
        Celular celular = celularRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CELULAR_NO_ENCONTRADO + id));
        long nuevoStock = (long) celular.getStock() + cantidad;
        if (nuevoStock > Integer.MAX_VALUE) {
            throw new CantidadInvalidaException("La cantidad supera el stock máximo permitido");
        }
        celular.setStock((int) nuevoStock);
        return toDTO(celularRepository.save(celular));
    }

    @Override
    public List<CelularResponseDTO> stockBajo() {
        return celularRepository.findAll().stream()
                .filter(c -> c.isActivo() && c.getStock() <= c.getStockMinimo())
                .map(this::toDTO).toList();
    }

    @Override
    public List<CelularResponseDTO> buscarPorModelo(String modelo) {
        return celularRepository.findByModeloContainingIgnoreCase(modelo).stream().map(this::toDTO).toList();
    }

    @Override
    public List<CelularResponseDTO> buscarPorSistemaOperativo(String sistemaOperativo) {
        return celularRepository.findBySistemaOperativo(sistemaOperativo).stream().map(this::toDTO).toList();
    }

    @Override
    public List<CelularResponseDTO> buscarLibres() {
        return celularRepository.findByEsLibreTrue().stream().map(this::toDTO).toList();
    }

    @Override
    public List<CelularResponseDTO> buscarPorRangoAlmacenamiento(int minGB, int maxGB) {
        if (minGB > maxGB) {
            throw new ValoresInvalidosException("El mínimo no puede ser mayor al máximo");
        }
        return celularRepository.findByAlmacenamientoGBBetween(minGB, maxGB).stream().map(this::toDTO).toList();
    }
}
