package com.adrian.sintaxis.repository;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Subcategoria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class AccesorioRepositoryTest {

    @Autowired
    private AccesorioRepository accesorioRepository;

    @Autowired
    private TestEntityManager entityManager;

    private Accesorio accesorio1;
    private Accesorio accesorio2;
    private Accesorio accesorio3;
    private Subcategoria subcategoria;

    @BeforeEach
    void setUp() {
        subcategoria = new Subcategoria();
        subcategoria.setNombre("Fundas Test");
        entityManager.persist(subcategoria);

        // Accesorio 1 - Funda Original (compatible con iPhone 15 Pro Max)
        accesorio1 = new Accesorio();
        accesorio1.setSubcategoria(subcategoria);
        accesorio1.setNombre("Funda de Silicona");
        accesorio1.setPrecio(25.99);
        accesorio1.setStock(100);
        accesorio1.setStockMinimo(10);
        accesorio1.setMarca("Samsung");
        accesorio1.setCategoria("Accesorio");
        accesorio1.setFechaAlta(LocalDateTime.now());
        accesorio1.setActivo(true);
        accesorio1.setTipoAccesorio("Funda");
        accesorio1.setColor("Negro");
        accesorio1.setMaterial("Silicona");
        accesorio1.setEsOriginal(true);
        accesorio1.setMarcasCompatibles(Arrays.asList("iPhone", "Samsung", "Google"));
        entityManager.persist(accesorio1);

        // Accesorio 2 - Cargador Compatible (compatible con iPhone)
        accesorio2 = new Accesorio();
        accesorio2.setSubcategoria(subcategoria);
        accesorio2.setNombre("Cargador USB-C");
        accesorio2.setPrecio(15.99);
        accesorio2.setStock(50);
        accesorio2.setStockMinimo(5);
        accesorio2.setMarca("Xiaomi");
        accesorio2.setCategoria("Accesorio");
        accesorio2.setFechaAlta(LocalDateTime.now());
        accesorio2.setActivo(true);
        accesorio2.setTipoAccesorio("Cargador");
        accesorio2.setColor("Blanco");
        accesorio2.setMaterial("Plástico");
        accesorio2.setEsOriginal(false);
        accesorio2.setMarcasCompatibles(Arrays.asList("iPhone", "Samsung", "Xiaomi", "Google"));
        entityManager.persist(accesorio2);

        // Accesorio 3 - Auriculares Originales (compatible con iPhone también)
        accesorio3 = new Accesorio();
        accesorio3.setNombre("Auriculares Bluetooth");
        accesorio3.setPrecio(89.99);
        accesorio3.setStock(25);
        accesorio3.setStockMinimo(5);
        accesorio3.setMarca("Sony");
        accesorio3.setCategoria("Accesorio");
        accesorio3.setFechaAlta(LocalDateTime.now());
        accesorio3.setActivo(true);
        accesorio3.setTipoAccesorio("Auriculares");
        accesorio3.setColor("Negro");
        accesorio3.setMaterial("Plástico");
        accesorio3.setEsOriginal(true);
        accesorio3.setMarcasCompatibles(Arrays.asList("iPhone", "Samsung", "Google", "Sony"));
        entityManager.persist(accesorio3);

        entityManager.flush();
    }

    @Test
    void findByTipoAccesorio_ShouldReturnAccesorios() {
        List<Accesorio> result = accesorioRepository.findByTipoAccesorio("Funda");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTipoAccesorio()).isEqualTo("Funda");
    }

    @Test
    void findByTipoAccesorio_ShouldReturnEmpty_WhenNotFound() {
        List<Accesorio> result = accesorioRepository.findByTipoAccesorio("Inexistente");

        assertThat(result).isEmpty();
    }

    @Test
    void findByEsOriginalTrue_ShouldReturnOnlyOriginalAccesorios() {
        List<Accesorio> result = accesorioRepository.findByEsOriginalTrue();
        assertThat(result)
                .hasSize(2)
                .allMatch(Accesorio::isEsOriginal)
                .extracting("nombre")
                .containsExactlyInAnyOrder("Funda de Silicona", "Auriculares Bluetooth");
    }

    @Test
    void findByEsOriginalTrue_ShouldReturnEmpty_WhenNoOriginales() {
        accesorio1.setEsOriginal(false);
        accesorio3.setEsOriginal(false);
        entityManager.persist(accesorio1);
        entityManager.persist(accesorio3);
        entityManager.flush();

        List<Accesorio> result = accesorioRepository.findByEsOriginalTrue();

        assertThat(result).isEmpty();
    }

    @Test
    void findByMarcasCompatiblesContaining_ShouldReturnAccesorios() {
        // ✅ CORREGIDO: Usar "iPhone" que está presente en los 3 accesorios
        List<Accesorio> result = accesorioRepository.findByMarcasCompatiblesContaining("iPhone");

        // ✅ Ahora todos los 3 accesorios tienen "iPhone" en sus marcas compatibles
        assertThat(result).hasSize(3);
        assertThat(result).extracting("nombre").containsExactlyInAnyOrder(
                "Funda de Silicona",
                "Cargador USB-C",
                "Auriculares Bluetooth"
        );
    }

    @Test
    void findByMarcasCompatiblesContaining_ShouldReturnEmpty_WhenNotFound() {
        List<Accesorio> result = accesorioRepository.findByMarcasCompatiblesContaining("MarcaInexistente");

        assertThat(result).isEmpty();
    }

    @Test
    void findByMarcasCompatiblesContaining_ShouldReturnSpecificBrand() {
        // ✅ Buscar una marca que solo esté en un accesorio
        List<Accesorio> result = accesorioRepository.findByMarcasCompatiblesContaining("Xiaomi");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getNombre()).isEqualTo("Cargador USB-C");
    }

    @Test
    void findBySubcategoriaIdSubcategoria_ShouldReturnOnlyAccesoriosOfThatSubcategoria() {
        Long idSubcategoria = subcategoria.getIdSubcategoria();

        List<Accesorio> resultado = accesorioRepository.findBySubcategoriaIdSubcategoria(idSubcategoria);

        assertThat(resultado).hasSize(2);
        assertThat(accesorioRepository.countBySubcategoriaIdSubcategoria(idSubcategoria)).isEqualTo(2);
        assertThat(resultado).extracting("nombre")
                .containsExactlyInAnyOrder("Funda de Silicona", "Cargador USB-C");
    }

    @Test
    void findAllOrderedBySubcategoriaNombre_ShouldGroupBySubcategoriaAscAndIdDescWithNullsLast() {
        Subcategoria auriculares = new Subcategoria();
        auriculares.setNombre("Auriculares Test");
        entityManager.persist(auriculares);

        Subcategoria cargadores = new Subcategoria();
        cargadores.setNombre("Cargadores Test");
        entityManager.persist(cargadores);

        // Se crean en orden ascendente para comprobar que el ID más nuevo queda primero.
        Accesorio auricularViejo = crearAccesorio("Auricular viejo", auriculares);
        Accesorio auricularNuevo = crearAccesorio("Auricular nuevo", auriculares);
        Accesorio cargadorNuevo = crearAccesorio("Cargador nuevo", cargadores);
        entityManager.flush();

        List<Accesorio> resultado = accesorioRepository.findAllOrderedBySubcategoriaNombre();

        // Auriculares (ASC) + ID DESC, Cargadores (ASC), Fundas (ASC) + ID DESC y NULL al final.
        assertThat(resultado).extracting(Accesorio::getNombre)
                .containsExactly(
                        "Auricular nuevo",
                        "Auricular viejo",
                        "Cargador nuevo",
                        "Cargador USB-C",
                        "Funda de Silicona",
                        "Auriculares Bluetooth"
                );
        assertThat(resultado).extracting(Accesorio::getIdProducto)
                .containsExactly(
                        auricularNuevo.getIdProducto(),
                        auricularViejo.getIdProducto(),
                        cargadorNuevo.getIdProducto(),
                        accesorio2.getIdProducto(),
                        accesorio1.getIdProducto(),
                        accesorio3.getIdProducto()
                );
        assertThat(resultado.get(resultado.size() - 1).getSubcategoria()).isNull();
    }

    @Test
    void findAllOrderedBySubcategoriaNombrePaged_ShouldApplySameOrder() {
        Subcategoria auriculares = new Subcategoria();
        auriculares.setNombre("Auriculares Test");
        entityManager.persist(auriculares);

        Accesorio auricularViejo = crearAccesorio("Auricular viejo", auriculares);
        Accesorio auricularNuevo = crearAccesorio("Auricular nuevo", auriculares);
        entityManager.flush();

        Page<Accesorio> resultado = accesorioRepository.findAllOrderedBySubcategoriaNombre(PageRequest.of(0, 10));

        assertThat(resultado.getContent()).extracting(Accesorio::getNombre)
                .containsSubsequence("Auricular nuevo", "Auricular viejo");
        assertThat(resultado.getContent().get(0).getIdProducto())
                .isEqualTo(auricularNuevo.getIdProducto());
        assertThat(resultado.getTotalElements()).isGreaterThanOrEqualTo(5);
    }

    @Test
    void findAllOrderedBySubcategoriaNombre_ShouldExcludeInactiveAccesorios() {
        Accesorio inactivo = new Accesorio();
        inactivo.setNombre("Accesorio borrado");
        inactivo.setPrecio(10.0);
        inactivo.setStock(5);
        inactivo.setStockMinimo(1);
        inactivo.setCategoria("Accesorio");
        inactivo.setFechaAlta(LocalDateTime.now());
        inactivo.setActivo(false);
        entityManager.persist(inactivo);
        entityManager.flush();

        List<Accesorio> resultado = accesorioRepository.findAllOrderedBySubcategoriaNombre();

        assertThat(resultado).extracting(Accesorio::getNombre).doesNotContain("Accesorio borrado");
        assertThat(resultado).allMatch(Accesorio::isActivo);
    }

    private Accesorio crearAccesorio(String nombre, Subcategoria subcategoria) {
        Accesorio accesorio = new Accesorio();
        accesorio.setNombre(nombre);
        accesorio.setSubcategoria(subcategoria);
        accesorio.setPrecio(10.0);
        accesorio.setStock(10);
        accesorio.setStockMinimo(1);
        accesorio.setCategoria("Accesorio");
        accesorio.setFechaAlta(LocalDateTime.now());
        accesorio.setActivo(true);
        entityManager.persist(accesorio);
        return accesorio;
    }
}