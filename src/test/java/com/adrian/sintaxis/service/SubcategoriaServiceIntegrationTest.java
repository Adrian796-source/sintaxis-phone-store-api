package com.adrian.sintaxis.service;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.exception.SubcategoriaEnUsoException;
import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Subcategoria;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.SubcategoriaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba de integración real (H2) del flujo de eliminación de subcategorías:
 * verifica que una subcategoría con productos asociados no puede eliminarse
 * (se rechaza con conflicto, sin romper la clave foránea) y que una sin
 * productos se elimina correctamente.
 */
@DataJpaTest
@ActiveProfiles("test")
class SubcategoriaServiceIntegrationTest {

    @Autowired
    private SubcategoriaRepository subcategoriaRepository;

    @Autowired
    private AccesorioRepository accesorioRepository;

    @Autowired
    private CelularRepository celularRepository;

    private SubcategoriaService subcategoriaService;

    @BeforeEach
    void setUp() {
        subcategoriaService = new SubcategoriaService(subcategoriaRepository, accesorioRepository, celularRepository);
    }

    @Test
    void eliminar_conAccesoriosAsociados_lanzaConflictoYSinBorrar() {
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setNombre("Templados");
        subcategoriaRepository.save(subcategoria);

        Accesorio accesorio = new Accesorio();
        accesorio.setNombre("Templado Vidrio 9H");
        accesorio.setPrecio(9.99);
        accesorio.setStock(20);
        accesorio.setStockMinimo(3);
        accesorio.setMarca("Genérico");
        accesorio.setCategoria("Accesorio");
        accesorio.setFechaAlta(LocalDateTime.now());
        accesorio.setActivo(true);
        accesorio.setTipoAccesorio("Templado");
        accesorio.setSubcategoria(subcategoria);
        accesorioRepository.save(accesorio);

        accesorioRepository.flush();

        Long idSubcategoria = subcategoria.getIdSubcategoria();
        assertThatThrownBy(() -> subcategoriaService.eliminar(idSubcategoria))
                .isInstanceOf(SubcategoriaEnUsoException.class)
                .hasMessageContaining("productos asociados");

        // La subcategoría y su producto siguen intactos (sin desvinculación ni borrado).
        assertThat(subcategoriaRepository.findById(subcategoria.getIdSubcategoria())).isPresent();
        Accesorio recargado = accesorioRepository.findById(accesorio.getIdProducto()).orElseThrow();
        assertThat(recargado.getSubcategoria()).isNotNull();
        assertThat(recargado.getSubcategoria().getIdSubcategoria()).isEqualTo(subcategoria.getIdSubcategoria());
    }

    @Test
    void eliminar_conCelularesAsociados_lanzaConflictoYSinBorrar() {
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setNombre("Motorola");
        subcategoria.setTipo(Subcategoria.TIPO_CELULAR);
        subcategoriaRepository.save(subcategoria);

        Celular celular = new Celular();
        celular.setNombre("Motorola Edge 50 Pro");
        celular.setPrecio(799.99);
        celular.setStock(10);
        celular.setStockMinimo(2);
        celular.setMarca("Motorola");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Edge 50 Pro");
        celular.setSubcategoria(subcategoria);
        celularRepository.save(celular);

        celularRepository.flush();

        Long idSubcategoria = subcategoria.getIdSubcategoria();
        assertThatThrownBy(() -> subcategoriaService.eliminar(idSubcategoria))
                .isInstanceOf(SubcategoriaEnUsoException.class)
                .hasMessageContaining("productos asociados");

        assertThat(subcategoriaRepository.findById(subcategoria.getIdSubcategoria())).isPresent();
        Celular recargado = celularRepository.findById(celular.getIdProducto()).orElseThrow();
        assertThat(recargado.getSubcategoria()).isNotNull();
    }

    @Test
    void eliminar_sinProductosAsociados_borraLaSubcategoria() {
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setNombre("Auriculares");
        subcategoriaRepository.save(subcategoria);

        subcategoriaRepository.flush();

        subcategoriaService.eliminar(subcategoria.getIdSubcategoria());

        assertThat(subcategoriaRepository.findById(subcategoria.getIdSubcategoria())).isEmpty();
    }
}
