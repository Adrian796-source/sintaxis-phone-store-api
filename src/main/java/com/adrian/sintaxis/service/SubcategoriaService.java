package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.SubcategoriaDTO;
import com.adrian.sintaxis.exception.ResourceNotFoundException;
import com.adrian.sintaxis.exception.ValoresInvalidosException;
import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Subcategoria;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.SubcategoriaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SubcategoriaService {

    private final SubcategoriaRepository subcategoriaRepository;
    private final AccesorioRepository accesorioRepository;
    private final CelularRepository celularRepository;

    public SubcategoriaService(SubcategoriaRepository subcategoriaRepository,
                               AccesorioRepository accesorioRepository,
                               CelularRepository celularRepository) {
        this.subcategoriaRepository = subcategoriaRepository;
        this.accesorioRepository = accesorioRepository;
        this.celularRepository = celularRepository;
    }

    @Transactional(readOnly = true)
    public List<SubcategoriaDTO> listarTodas() {
        return subcategoriaRepository.findAll().stream()
                .map(this.subcategoriaToDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<SubcategoriaDTO> listarPorTipo(String tipo) {
        if (tipo == null || tipo.trim().isEmpty()) {
            return listarTodas();
        }

        String tipoNormalizado = normalizarTipo(tipo, null);
        List<Subcategoria> subcategorias = Subcategoria.TIPO_ACCESORIO.equals(tipoNormalizado)
                ? subcategoriaRepository.findByTipoIgnoreCaseOrTipoIsNullOrderByNombreAsc(tipoNormalizado)
                : subcategoriaRepository.findByTipoIgnoreCaseOrderByNombreAsc(tipoNormalizado);

        return subcategorias.stream()
                .map(this.subcategoriaToDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    public SubcategoriaDTO guardar(SubcategoriaDTO dto) {
        String nombre = normalizarNombre(dto.getNombre());
        String tipo = normalizarTipo(dto.getTipo(), Subcategoria.TIPO_ACCESORIO);

        if (subcategoriaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ValoresInvalidosException("Ya existe una subcategoría con el nombre: " + nombre);
        }

        Subcategoria sub = new Subcategoria();
        sub.setNombre(nombre);
        sub.setTipo(tipo);
        return subcategoriaToDTO.apply(subcategoriaRepository.save(sub));
    }

    @Transactional
    public SubcategoriaDTO actualizar(Long id, SubcategoriaDTO dto) {
        Subcategoria sub = buscarPorId(id);
        String nombre = normalizarNombre(dto.getNombre());

        if (subcategoriaRepository.existsByNombreIgnoreCaseAndIdSubcategoriaNot(nombre, id)) {
            throw new ValoresInvalidosException("Ya existe otra subcategoría con el nombre: " + nombre);
        }

        sub.setNombre(nombre);

        String tipoActual = (sub.getTipo() == null || sub.getTipo().trim().isEmpty())
                ? Subcategoria.TIPO_ACCESORIO
                : normalizarTipo(sub.getTipo(), Subcategoria.TIPO_ACCESORIO);
        String tipoNuevo = (dto.getTipo() == null || dto.getTipo().trim().isEmpty())
                ? tipoActual
                : normalizarTipo(dto.getTipo(), null);

        if (!tipoActual.equals(tipoNuevo)) {
            validarCambioDeTipo(id, tipoNuevo);
        }
        sub.setTipo(tipoNuevo);

        return subcategoriaToDTO.apply(subcategoriaRepository.save(sub));
    }

    /**
     * Elimina una subcategoría desvinculando previamente a todos los productos
     * asociados (accesorios y celulares). De esta forma no se rompe la
     * integridad referencial ni se pierde el inventario: los productos
     * permanecen disponibles y quedan con subcategoría nula (N/A).
     */
    @Transactional
    public void eliminar(Long id) {
        Subcategoria sub = buscarPorId(id);

        // Desvinculamos los accesorios asociados para preservar el inventario y la integridad referencial.
        List<Accesorio> accesorios = accesorioRepository.findBySubcategoriaIdSubcategoria(id);
        if (!accesorios.isEmpty()) {
            accesorios.forEach(accesorio -> accesorio.setSubcategoria(null));
            accesorioRepository.saveAll(accesorios);
        }

        // Desvinculamos también los celulares asociados (subcategorías de marca).
        List<Celular> celulares = celularRepository.findBySubcategoriaIdSubcategoria(id);
        if (!celulares.isEmpty()) {
            celulares.forEach(celular -> celular.setSubcategoria(null));
            celularRepository.saveAll(celulares);
        }

        subcategoriaRepository.delete(sub);
    }

    private Subcategoria buscarPorId(Long id) {
        return subcategoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Subcategoría no encontrada con ID: " + id));
    }

    /**
     * Evita dejar productos con una subcategoría de un tipo incompatible.
     * Reclasificar solo es posible cuando no hay productos del tipo anterior.
     */
    private void validarCambioDeTipo(Long id, String tipoNuevo) {
        if (Subcategoria.TIPO_CELULAR.equals(tipoNuevo)
                && accesorioRepository.countBySubcategoriaIdSubcategoria(id) > 0) {
            throw new ValoresInvalidosException(
                    "No se puede cambiar a tipo Celular: la subcategoría tiene accesorios asociados.");
        }
        if (Subcategoria.TIPO_ACCESORIO.equals(tipoNuevo)
                && celularRepository.countBySubcategoriaIdSubcategoria(id) > 0) {
            throw new ValoresInvalidosException(
                    "No se puede cambiar a tipo Accesorio: la subcategoría tiene celulares asociados.");
        }
    }

    private String normalizarNombre(String nombre) {
        if (nombre == null || nombre.trim().isEmpty()) {
            throw new ValoresInvalidosException("El nombre de la subcategoría es obligatorio");
        }
        return nombre.trim();
    }

    private String normalizarTipo(String tipo, String porDefecto) {
        if (tipo == null || tipo.trim().isEmpty()) {
            return porDefecto;
        }
        String tipoNormalizado = tipo.trim().toUpperCase(Locale.ROOT);
        if (!Subcategoria.TIPO_CELULAR.equals(tipoNormalizado)
                && !Subcategoria.TIPO_ACCESORIO.equals(tipoNormalizado)) {
            throw new ValoresInvalidosException("El tipo de subcategoría debe ser CELULAR o ACCESORIO");
        }
        return tipoNormalizado;
    }

    private final Function<Subcategoria, SubcategoriaDTO> subcategoriaToDTO = sub -> {
        SubcategoriaDTO dto = new SubcategoriaDTO();
        dto.setIdSubcategoria(sub.getIdSubcategoria());
        dto.setNombre(sub.getNombre());
        String tipo = sub.getTipo();
        dto.setTipo(tipo == null || tipo.trim().isEmpty() ? Subcategoria.TIPO_ACCESORIO : tipo);
        return dto;
    };
}
