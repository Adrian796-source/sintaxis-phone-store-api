package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Long> {
    List<Producto> findByCategoria(String categoria);
    List<Producto> findByMarca(String marca);
    List<Producto> findByActivoTrue();
    List<Producto> findByStockGreaterThan(int stock);
    //####### Aca agrego un metodo para traer las imagenes
    List<Producto> findByNombreContaining(String nombre);


    @Query("SELECT p FROM Producto p WHERE p.activo = true AND p.stock <= p.stockMinimo")
    List<Producto> findProductosConStockBajo();

    /**
     * Decremento atómico y condicional de stock. La base de datos evalúa
     * "stock >= cantidad" en la misma sentencia, por lo que dos checkouts
     * concurrentes no pueden dejar el stock en negativo. Devuelve 0 si no
     * había stock suficiente (o el producto no existe).
     */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Producto p SET p.stock = p.stock - :cantidad " +
            "WHERE p.idProducto = :idProducto AND p.stock >= :cantidad AND p.activo = true " +
            "AND :cantidad > 0")
    int reducirStockAtomico(@Param("idProducto") Long idProducto, @Param("cantidad") int cantidad);
}
