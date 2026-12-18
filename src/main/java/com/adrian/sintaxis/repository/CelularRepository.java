package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Celular;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CelularRepository extends JpaRepository<Celular, Long>, JpaSpecificationExecutor<Celular> {
    List<Celular> findByModeloContainingIgnoreCase(String modelo);
    List<Celular> findBySistemaOperativo(String sistemaOperativo);
    List<Celular> findByEsLibreTrue();
    List<Celular> findByAlmacenamientoGBBetween(int min, int max);

    List<Celular> findBySubcategoriaIdSubcategoria(Long idSubcategoria);
    long countBySubcategoriaIdSubcategoria(Long idSubcategoria);

    /**
     * Orden compuesto para el listado de celulares:
     * 1) nombre de subcategoría ASC (marca),
     * 2) id de celular DESC (los más nuevos primero dentro de cada grupo).
     * Los celulares sin subcategoría quedan al final (NULLS LAST) usando un
     * CASE portable.
     */
    String ORDEN_SUBCATEGORIA_ID_DESC =
            " ORDER BY CASE WHEN s.nombre IS NULL THEN 1 ELSE 0 END ASC, s.nombre ASC, c.idProducto DESC";

    @Query(value = "SELECT c FROM Celular c LEFT JOIN c.subcategoria s WHERE c.activo = true" + ORDEN_SUBCATEGORIA_ID_DESC,
            countQuery = "SELECT COUNT(c) FROM Celular c WHERE c.activo = true")
    Page<Celular> findAllOrderedBySubcategoriaNombre(Pageable pageable);

    @Query("SELECT c FROM Celular c LEFT JOIN c.subcategoria s WHERE c.activo = true" + ORDEN_SUBCATEGORIA_ID_DESC)
    List<Celular> findAllOrderedBySubcategoriaNombre();

    //##### Agrego un metodo para buscar por marca imagenes
    List<Celular> findByMarca(String marca);
}
