package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Producto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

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
     * Carga un producto con bloqueo pesimista de escritura (SELECT ... FOR UPDATE).
     * El lock se mantiene hasta el commit de la transacción, serializando los
     * checkouts concurrentes sobre la misma unidad. Se usa en el decremento de
     * stock para impedir la sobreventa de la última unidad disponible.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Producto p WHERE p.idProducto = :idProducto")
    Optional<Producto> findByIdForUpdate(@Param("idProducto") Long idProducto);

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
