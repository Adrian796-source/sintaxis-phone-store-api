package com.adrian.sintaxis.service;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.DetalleVenta;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifica con H2 real que el stock reservado por un checkout abandonado se
 * libera. Sin esto, un cliente podía bloquear todo el inventario creando
 * ventas Pendientes que nunca paga.
 */
@SpringBootTest
@ActiveProfiles("test")
class VentaPendienteExpiryIntegrationTest {

    @Autowired
    private VentaService ventaService;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Test
    void cancelsExpiredPendingSaleAndRestoresReservedStock() {
        Celular producto = new Celular();
        producto.setNombre("Producto expiración");
        producto.setDescripcion("Stock reservado por checkout abandonado");
        producto.setPrecio(500.0);
        producto.setStock(3); // 5 originales - 2 reservados por la venta Pendiente
        producto.setStockMinimo(1);
        producto.setMarca("Sintaxis");
        producto.setCategoria("Celular");
        producto.setFechaAlta(LocalDateTime.now());
        producto.setActivo(true);
        producto.setModelo("Expiry");
        producto.setAlmacenamientoGB(128);
        producto.setRamGB(8);
        producto.setColor("Negro");
        producto.setProcesador("Test");
        producto.setPantallaPulgadas(6.1);
        producto.setBateriaMAh(4000);
        producto.setSistemaOperativo("Android");
        producto.setEsLibre(true);
        producto = celularRepository.saveAndFlush(producto);

        Cliente cliente = new Cliente();
        cliente.setNombre("Cliente Expiración");
        cliente.setApellido("Test");
        cliente.setEmail("expiry.cliente@sintaxis.test");
        cliente.setTelefono("000");
        cliente.setDireccion("Test");
        cliente.setFechaRegistro(LocalDateTime.now());
        cliente.setActivo(true);
        cliente = clienteRepository.saveAndFlush(cliente);

        Venta venta = new Venta();
        venta.setFecha(LocalDateTime.now().minusHours(2));
        venta.setEstado("Pendiente");
        venta.setMetodoPago("EFECTIVO");
        venta.setSubtotal(1000.0);
        venta.setDescuento(0.0);
        venta.setTotal(1000.0);
        venta.setActivo(true);
        venta.setCliente(cliente);

        DetalleVenta detalle = new DetalleVenta();
        detalle.setProducto(producto);
        detalle.setCantidad(2);
        detalle.setPrecioUnitario(500.0);
        detalle.setVenta(venta);
        venta.setDetalles(new ArrayList<>(List.of(detalle)));

        Long idVenta = ventaRepository.saveAndFlush(venta).getIdVenta();

        int canceladas = ventaService.cancelarPendientesExpiradas(60);

        assertThat(canceladas).isEqualTo(1);

        Venta actualizada = ventaRepository.findById(idVenta).orElseThrow();
        assertThat(actualizada.getEstado()).isEqualTo("Cancelada");
        assertThat(actualizada.isStockRestaurado()).isTrue();

        Celular productoActualizado = celularRepository.findById(producto.getIdProducto()).orElseThrow();
        assertThat(productoActualizado.getStock()).isEqualTo(5);
    }
}
