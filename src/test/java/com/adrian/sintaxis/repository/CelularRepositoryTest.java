package com.adrian.sintaxis.repository;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Subcategoria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class CelularRepositoryTest {

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private TestEntityManager entityManager;

    private Celular celular1;
    private Celular celular2;
    private Celular celular3;

    @BeforeEach
    void setUp() {
        // Celular 1 - Samsung, Android, Libre
        celular1 = new Celular();
        celular1.setNombre("Samsung Galaxy S24 Ultra");
        celular1.setPrecio(1499.99);
        celular1.setStock(50);
        celular1.setStockMinimo(5);
        celular1.setMarca("Samsung");
        celular1.setCategoria("Celular");
        celular1.setFechaAlta(LocalDateTime.now());
        celular1.setActivo(true);
        celular1.setModelo("Galaxy S24 Ultra");
        celular1.setAlmacenamientoGB(512);
        celular1.setRamGB(12);
        celular1.setColor("Negro");
        celular1.setProcesador("Snapdragon 8 Gen 3");
        celular1.setPantallaPulgadas(6.8);
        celular1.setBateriaMAh(5000);
        celular1.setSistemaOperativo("Android 14");
        celular1.setEsLibre(true);
        entityManager.persist(celular1);

        // Celular 2 - Apple, iOS, No Libre
        celular2 = new Celular();
        celular2.setNombre("iPhone 15 Pro Max");
        celular2.setPrecio(1799.99);
        celular2.setStock(30);
        celular2.setStockMinimo(5);
        celular2.setMarca("Apple");
        celular2.setCategoria("Celular");
        celular2.setFechaAlta(LocalDateTime.now());
        celular2.setActivo(true);
        celular2.setModelo("iPhone 15 Pro Max");
        celular2.setAlmacenamientoGB(256);
        celular2.setRamGB(8);
        celular2.setColor("Titanio");
        celular2.setProcesador("A17 Pro");
        celular2.setPantallaPulgadas(6.7);
        celular2.setBateriaMAh(4422);
        celular2.setSistemaOperativo("iOS 17");
        celular2.setEsLibre(false);
        entityManager.persist(celular2);

        // Celular 3 - Xiaomi, Android, Libre
        celular3 = new Celular();
        celular3.setNombre("Xiaomi 14 Pro");
        celular3.setPrecio(999.99);
        celular3.setStock(20);
        celular3.setStockMinimo(3);
        celular3.setMarca("Xiaomi");
        celular3.setCategoria("Celular");
        celular3.setFechaAlta(LocalDateTime.now());
        celular3.setActivo(true);
        celular3.setModelo("14 Pro");
        celular3.setAlmacenamientoGB(128);
        celular3.setRamGB(8);
        celular3.setColor("Negro");
        celular3.setProcesador("Snapdragon 8 Gen 3");
        celular3.setPantallaPulgadas(6.36);
        celular3.setBateriaMAh(4610);
        celular3.setSistemaOperativo("Android 14");
        celular3.setEsLibre(true);
        entityManager.persist(celular3);

        entityManager.flush();
    }

    @Test
    void findByModeloContainingIgnoreCase_ShouldReturnCelulares() {
        List<Celular> result = celularRepository.findByModeloContainingIgnoreCase("galaxy");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getModelo()).isEqualTo("Galaxy S24 Ultra");
    }

    @Test
    void findByModeloContainingIgnoreCase_ShouldReturnEmpty_WhenNotFound() {
        List<Celular> result = celularRepository.findByModeloContainingIgnoreCase("inexistente");

        assertThat(result).isEmpty();
    }

    @Test
    void findBySistemaOperativo_ShouldReturnCelulares() {
        List<Celular> result = celularRepository.findBySistemaOperativo("Android 14");
        assertThat(result)
                .hasSize(2)
                .allMatch(c -> c.getSistemaOperativo().equals("Android 14"));
    }

    @Test
    void findBySistemaOperativo_ShouldReturnEmpty_WhenNotFound() {
        List<Celular> result = celularRepository.findBySistemaOperativo("Windows");

        assertThat(result).isEmpty();
    }

    @Test
    void findByEsLibreTrue_ShouldReturnOnlyLibreCelulares() {
        List<Celular> result = celularRepository.findByEsLibreTrue();
        assertThat(result)
                .hasSize(2)
                .allMatch(Celular::isEsLibre);
    }

    @Test
    void findByAlmacenamientoGBBetween_ShouldReturnCelularesInRange() {
        List<Celular> result = celularRepository.findByAlmacenamientoGBBetween(200, 400);
        assertThat(result)
                .hasSize(1)
                .first()
                .extracting(Celular::getAlmacenamientoGB)
                .isEqualTo(256);
    }

    @Test
    void findByAlmacenamientoGBBetween_ShouldReturnEmpty_WhenNoCelulares() {
        List<Celular> result = celularRepository.findByAlmacenamientoGBBetween(1000, 2000);

        assertThat(result).isEmpty();
    }

    @Test
    void findByMarca_ShouldReturnCelulares() {
        List<Celular> result = celularRepository.findByMarca("Apple");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getMarca()).isEqualTo("Apple");
    }

    @Test
    void findBySubcategoriaIdSubcategoria_ShouldReturnOnlyCelularesOfThatSubcategoria() {
        Subcategoria samsung = crearSubcategoria("Samsung Test", Subcategoria.TIPO_CELULAR);
        Celular galaxyA = crearCelular("Galaxy A55", samsung);
        Celular galaxyS = crearCelular("Galaxy S24", samsung);
        entityManager.flush();

        List<Celular> resultado = celularRepository.findBySubcategoriaIdSubcategoria(samsung.getIdSubcategoria());

        assertThat(resultado).hasSize(2);
        assertThat(resultado).extracting(Celular::getNombre)
                .containsExactlyInAnyOrder("Galaxy A55", "Galaxy S24");
        assertThat(celularRepository.countBySubcategoriaIdSubcategoria(samsung.getIdSubcategoria()))
                .isEqualTo(2);
        assertThat(galaxyA.getSubcategoria().getIdSubcategoria())
                .isEqualTo(galaxyS.getSubcategoria().getIdSubcategoria());
    }

    @Test
    void findAllOrderedBySubcategoriaNombre_ShouldGroupBySubcategoriaAscAndIdDescWithNullsLast() {
        Subcategoria samsung = crearSubcategoria("Samsung Test", Subcategoria.TIPO_CELULAR);
        Subcategoria xiaomi = crearSubcategoria("Xiaomi Test", Subcategoria.TIPO_CELULAR);

        Celular samsungViejo = crearCelular("Samsung viejo", samsung);
        Celular samsungNuevo = crearCelular("Samsung nuevo", samsung);
        Celular xiaomiNuevo = crearCelular("Xiaomi nuevo", xiaomi);
        entityManager.flush();

        List<Celular> resultado = celularRepository.findAllOrderedBySubcategoriaNombre();

        assertThat(resultado).extracting(Celular::getNombre)
                .containsExactly(
                        "Samsung nuevo",
                        "Samsung viejo",
                        "Xiaomi nuevo",
                        "Xiaomi 14 Pro",
                        "iPhone 15 Pro Max",
                        "Samsung Galaxy S24 Ultra"
                );
        assertThat(resultado).extracting(Celular::getIdProducto)
                .containsExactly(
                        samsungNuevo.getIdProducto(),
                        samsungViejo.getIdProducto(),
                        xiaomiNuevo.getIdProducto(),
                        celular3.getIdProducto(),
                        celular2.getIdProducto(),
                        celular1.getIdProducto()
                );
        assertThat(resultado.get(0).getSubcategoria().getNombre()).isEqualTo("Samsung Test");
        assertThat(resultado.get(resultado.size() - 1).getSubcategoria()).isNull();
    }

    @Test
    void findAllOrderedBySubcategoriaNombrePaged_ShouldApplySameOrder() {
        Subcategoria samsung = crearSubcategoria("Samsung Test", Subcategoria.TIPO_CELULAR);
        Celular samsungViejo = crearCelular("Samsung viejo", samsung);
        Celular samsungNuevo = crearCelular("Samsung nuevo", samsung);
        entityManager.flush();

        Page<Celular> resultado = celularRepository.findAllOrderedBySubcategoriaNombre(PageRequest.of(0, 10));

        assertThat(resultado.getContent()).extracting(Celular::getNombre)
                .containsSubsequence("Samsung nuevo", "Samsung viejo");
        assertThat(resultado.getContent().get(0).getIdProducto())
                .isEqualTo(samsungNuevo.getIdProducto());
        assertThat(resultado.getTotalElements()).isGreaterThanOrEqualTo(5);
    }

    @Test
    void findAllOrderedBySubcategoriaNombre_ShouldExcludeInactiveCelulares() {
        Celular inactivo = new Celular();
        inactivo.setNombre("Celular borrado");
        inactivo.setPrecio(500.0);
        inactivo.setStock(5);
        inactivo.setStockMinimo(1);
        inactivo.setMarca("Genérica");
        inactivo.setCategoria("Celular");
        inactivo.setFechaAlta(LocalDateTime.now());
        inactivo.setActivo(false);
        inactivo.setModelo("Borrado");
        entityManager.persist(inactivo);
        entityManager.flush();

        List<Celular> resultado = celularRepository.findAllOrderedBySubcategoriaNombre();

        assertThat(resultado).extracting(Celular::getNombre).doesNotContain("Celular borrado");
        assertThat(resultado).allMatch(Celular::isActivo);
    }

    private Subcategoria crearSubcategoria(String nombre, String tipo) {
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setNombre(nombre);
        subcategoria.setTipo(tipo);
        entityManager.persist(subcategoria);
        return subcategoria;
    }

    private Celular crearCelular(String nombre, Subcategoria subcategoria) {
        Celular celular = new Celular();
        celular.setNombre(nombre);
        celular.setSubcategoria(subcategoria);
        celular.setPrecio(999.99);
        celular.setStock(10);
        celular.setStockMinimo(1);
        celular.setMarca(subcategoria.getNombre());
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo(nombre);
        entityManager.persist(celular);
        return celular;
    }
}