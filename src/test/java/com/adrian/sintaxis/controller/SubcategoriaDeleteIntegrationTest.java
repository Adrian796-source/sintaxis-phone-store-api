package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Subcategoria;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.SubcategoriaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifica en H2 (perfil test) el flujo HTTP de eliminación de subcategorías:
 * con productos asociados responde 409 Conflict con mensaje genérico (sin
 * stacktrace ni detalles internos) y sin borrar nada; sin productos responde
 * 204 No Content y elimina la subcategoría.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SubcategoriaDeleteIntegrationTest {

    private static final String MENSAJE_GENERICO =
            "No se puede eliminar la subcategoría porque tiene productos asociados.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SubcategoriaRepository subcategoriaRepository;

    @Autowired
    private AccesorioRepository accesorioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @WithMockUser(roles = "ADMIN")
    void eliminar_conProductosAsociados_responde409SinBorrarNiDesvincular() throws Exception {
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setNombre("Subcat Con Productos");
        subcategoria.setTipo(Subcategoria.TIPO_ACCESORIO);
        subcategoria = subcategoriaRepository.save(subcategoria);

        Accesorio accesorio = new Accesorio();
        accesorio.setNombre("Accesorio Asociado");
        accesorio.setPrecio(19.99);
        accesorio.setStock(10);
        accesorio.setStockMinimo(0);
        accesorio.setMarca("Marca");
        accesorio.setCategoria("Accesorio");
        accesorio.setFechaAlta(LocalDateTime.now());
        accesorio.setActivo(true);
        accesorio.setTipoAccesorio("Funda");
        accesorio.setSubcategoria(subcategoria);
        accesorio = accesorioRepository.save(accesorio);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(delete("/api/subcategorias/" + subcategoria.getIdSubcategoria()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(MENSAJE_GENERICO));

        // La subcategoría sigue presente y el producto sigue vinculado (sin borrado ni desvinculación).
        assertThat(subcategoriaRepository.findById(subcategoria.getIdSubcategoria())).isPresent();
        Accesorio recargado = accesorioRepository.findById(accesorio.getIdProducto()).orElseThrow();
        assertThat(recargado.getSubcategoria()).isNotNull();
        assertThat(recargado.getSubcategoria().getIdSubcategoria()).isEqualTo(subcategoria.getIdSubcategoria());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void eliminar_sinProductosAsociados_responde204YBorra() throws Exception {
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setNombre("Subcat Vacia");
        subcategoria.setTipo(Subcategoria.TIPO_ACCESORIO);
        subcategoria = subcategoriaRepository.save(subcategoria);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(delete("/api/subcategorias/" + subcategoria.getIdSubcategoria()))
                .andExpect(status().isNoContent());

        assertThat(subcategoriaRepository.findById(subcategoria.getIdSubcategoria())).isEmpty();
    }
}
