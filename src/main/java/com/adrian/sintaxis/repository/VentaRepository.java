package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Venta;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VentaRepository extends JpaRepository<Venta, Long> {

    /**
     * Carga la venta con bloqueo pesimista. Se usa para serializar webhooks
     * duplicados y cambios de estado concurrentes sobre la misma venta.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Venta v WHERE v.idVenta = :id")
    Optional<Venta> findByIdForUpdate(@Param("id") Long id);

    /**
     * Localiza una venta por su clave de idempotencia de checkout. Se usa para
     * responder un reintento (misma clave) devolviendo la venta ya creada en
     * lugar de crear una segunda.
     */
    Optional<Venta> findByIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

    @Query("SELECT DISTINCT v FROM Venta v LEFT JOIN FETCH v.detalles d LEFT JOIN FETCH d.producto LEFT JOIN FETCH v.cliente ORDER BY v.fecha DESC, v.idVenta DESC")
    List<Venta> findAllWithDetalles();

    @Query("SELECT DISTINCT v FROM Venta v LEFT JOIN FETCH v.detalles d LEFT JOIN FETCH d.producto LEFT JOIN FETCH v.cliente WHERE v.cliente.idCliente = :idCliente ORDER BY v.fecha DESC, v.idVenta DESC")
    List<Venta> findByClienteIdCliente(@Param("idCliente") Long idCliente);

    @Query("SELECT DISTINCT v FROM Venta v LEFT JOIN FETCH v.detalles d LEFT JOIN FETCH d.producto LEFT JOIN FETCH v.cliente WHERE v.estado = :estado ORDER BY v.fecha DESC, v.idVenta DESC")
    List<Venta> findByEstado(@Param("estado") String estado);

    @Query("SELECT DISTINCT v FROM Venta v LEFT JOIN FETCH v.detalles d LEFT JOIN FETCH d.producto LEFT JOIN FETCH v.cliente WHERE v.fecha BETWEEN :desde AND :hasta ORDER BY v.fecha DESC, v.idVenta DESC")
    List<Venta> findByFechaBetween(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    @Query("SELECT COALESCE(SUM(v.total), 0) FROM Venta v WHERE v.fecha BETWEEN :desde AND :hasta AND v.estado = 'Pagada'")
    Double totalRecaudadoEntreFechas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    @Query("SELECT v.estado, COUNT(v) FROM Venta v GROUP BY v.estado")
    List<Object[]> contarPorEstado();

    /**
     * Ventas Pendientes que superaron el tiempo máximo de reserva de stock.
     * Se usan para liberar inventario de checkouts abandonados.
     */
    @Query("SELECT v FROM Venta v WHERE v.estado = 'Pendiente' AND v.activo = true AND v.fecha < :limite")
    List<Venta> findPendientesAnterioresA(@Param("limite") LocalDateTime limite);

    @Query("SELECT v.cliente.idCliente, v.cliente.nombre, v.cliente.apellido, COUNT(v), SUM(v.total) FROM Venta v WHERE v.estado = 'Pagada' GROUP BY v.cliente.idCliente, v.cliente.nombre, v.cliente.apellido ORDER BY SUM(v.total) DESC")
    List<Object[]> topClientes();
}
