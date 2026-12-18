package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Accesorio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AccesorioRepository extends JpaRepository<Accesorio, Long>, JpaSpecificationExecutor<Accesorio> {
    List<Accesorio> findByTipoAccesorio(String tipoAccesorio);
    List<Accesorio> findByEsOriginalTrue();
    List<Accesorio> findByMarcasCompatiblesContaining(String marca);

    List<Accesorio> findBySubcategoriaIdSubcategoria(Long idSubcategoria);
    long countBySubcategoriaIdSubcategoria(Long idSubcategoria);

    /**
     * Orden compuesto para el listado de accesorios:
     * 1) nombre de subcategoría ASC (agrupa los accesorios de una misma subcategoría),
     * 2) id de accesorio DESC (los más nuevos primero dentro de cada grupo).
     * Los accesorios sin subcategoría se envían al final (NULLS LAST) usando un
     * CASE portable, evitando cualquier NullPointerException en el ordenamiento.
     */
    String ORDEN_SUBCATEGORIA_ID_DESC =
            " ORDER BY CASE WHEN s.nombre IS NULL THEN 1 ELSE 0 END ASC, s.nombre ASC, a.idProducto DESC";

    @Query(value = "SELECT a FROM Accesorio a LEFT JOIN a.subcategoria s WHERE a.activo = true" + ORDEN_SUBCATEGORIA_ID_DESC,
            countQuery = "SELECT COUNT(a) FROM Accesorio a WHERE a.activo = true")
    Page<Accesorio> findAllOrderedBySubcategoriaNombre(Pageable pageable);

    @Query("SELECT a FROM Accesorio a LEFT JOIN a.subcategoria s WHERE a.activo = true" + ORDEN_SUBCATEGORIA_ID_DESC)
    List<Accesorio> findAllOrderedBySubcategoriaNombre();
}
