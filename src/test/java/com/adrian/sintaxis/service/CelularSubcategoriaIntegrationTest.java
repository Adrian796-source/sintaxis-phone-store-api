package com.adrian.sintaxis.service;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.dto.CelularRequestDTO;
import com.adrian.sintaxis.dto.CelularResponseDTO;
import com.adrian.sintaxis.dto.SubcategoriaDTO;
import com.adrian.sintaxis.model.Subcategoria;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.SubcategoriaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flujo de integración real (H2): crear una subcategoría de celular,
 * asignarla a un teléfono, listarlo ordenado y filtrarlo por subcategoría.
 */
@DataJpaTest
@ActiveProfiles("test")
class CelularSubcategoriaIntegrationTest {

    @Autowired
    private SubcategoriaRepository subcategoriaRepository;

    @Autowired
    private AccesorioRepository accesorioRepository;

    @Autowired
    private CelularRepository celularRepository;

    private SubcategoriaService subcategoriaService;
    private CelularService celularService;

    @BeforeEach
    void setUp() {
        subcategoriaService = new SubcategoriaService(
                subcategoriaRepository, accesorioRepository, celularRepository);
        celularService = new CelularService(
                celularRepository, subcategoriaRepository, new ImagenStorageService());
    }

    @Test
    void flujoCompleto_crearSubcategoriaCelularAsignarlaListarYFiltrar() {
        SubcategoriaDTO subcategoriaDTO = new SubcategoriaDTO();
        subcategoriaDTO.setNombre("Samsung");
        subcategoriaDTO.setTipo(Subcategoria.TIPO_CELULAR);

        SubcategoriaDTO subcategoriaCreada = subcategoriaService.guardar(subcategoriaDTO);

        assertThat(subcategoriaCreada.getIdSubcategoria()).isNotNull();
        assertThat(subcategoriaCreada.getTipo()).isEqualTo(Subcategoria.TIPO_CELULAR);

        // La subcategoría recién creada aparece en el listado filtrado por tipo.
        assertThat(subcategoriaService.listarPorTipo(Subcategoria.TIPO_CELULAR))
                .extracting(SubcategoriaDTO::getNombre)
                .contains("Samsung");

        CelularRequestDTO request = crearRequestCelular(
                "Samsung Galaxy S24 Ultra", "Samsung", subcategoriaCreada.getIdSubcategoria());
        CelularResponseDTO creado = celularService.guardar(request);

        assertThat(creado.getSubcategoriaId()).isEqualTo(subcategoriaCreada.getIdSubcategoria());
        assertThat(creado.getSubcategoriaNombre()).isEqualTo("Samsung");

        // Listado ordenado por subcategoría.
        Page<CelularResponseDTO> listado = celularService.listarTodos(PageRequest.of(0, 10));
        assertThat(listado.getContent())
                .extracting(CelularResponseDTO::getNombre)
                .contains("Samsung Galaxy S24 Ultra");
        assertThat(listado.getContent().get(0).getSubcategoriaNombre()).isEqualTo("Samsung");

        // Filtro explícito por subcategoría (marca).
        Page<CelularResponseDTO> filtrado = celularService.buscarConFiltros(
                null, null, subcategoriaCreada.getIdSubcategoria(), null, null, null,
                PageRequest.of(0, 10));

        assertThat(filtrado.getContent()).hasSize(1);
        assertThat(filtrado.getContent().get(0).getNombre()).isEqualTo("Samsung Galaxy S24 Ultra");
        assertThat(filtrado.getContent().get(0).getSubcategoriaNombre()).isEqualTo("Samsung");
    }

    @Test
    void listarPorTipo_noMezclaSubcategoriasDeAccesoriosConCelulares() {
        SubcategoriaDTO accesorioDTO = new SubcategoriaDTO();
        accesorioDTO.setNombre("Fundas");
        accesorioDTO.setTipo(Subcategoria.TIPO_ACCESORIO);
        subcategoriaService.guardar(accesorioDTO);

        SubcategoriaDTO celularDTO = new SubcategoriaDTO();
        celularDTO.setNombre("Xiaomi");
        celularDTO.setTipo(Subcategoria.TIPO_CELULAR);
        subcategoriaService.guardar(celularDTO);

        List<SubcategoriaDTO> celulares = subcategoriaService.listarPorTipo(Subcategoria.TIPO_CELULAR);

        assertThat(celulares).extracting(SubcategoriaDTO::getNombre)
                .contains("Xiaomi")
                .doesNotContain("Fundas");
        assertThat(celulares).allMatch(s -> Subcategoria.TIPO_CELULAR.equals(s.getTipo()));
    }

    private CelularRequestDTO crearRequestCelular(String nombre, String marca, Long subcategoriaId) {
        CelularRequestDTO dto = new CelularRequestDTO();
        dto.setNombre(nombre);
        dto.setDescripcion("Smartphone de prueba");
        dto.setPrecio(1499.99);
        dto.setStock(10);
        dto.setStockMinimo(2);
        dto.setMarca(marca);
        dto.setSubcategoriaId(subcategoriaId);
        dto.setModelo("Galaxy S24 Ultra");
        dto.setAlmacenamientoGB(512);
        dto.setRamGB(12);
        dto.setColor("Negro");
        dto.setProcesador("Snapdragon 8 Gen 3");
        dto.setPantallaPulgadas(6.8);
        dto.setBateriaMAh(5000);
        dto.setSistemaOperativo("Android 14");
        dto.setEsLibre(true);
        return dto;
    }
}
