package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.VentaResponseDTO;
import com.adrian.sintaxis.exception.EstadoInvalidoException;
import com.adrian.sintaxis.exception.PagoMontoInvalidoException;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.DetalleVenta;
import com.adrian.sintaxis.model.Producto;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ProductoRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("test")
class VentaServiceMercadoPagoTest {

    @Mock
    private VentaRepository ventaRepository;
    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private ProductoRepository productoRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private ClienteService clienteService;

    @InjectMocks
    private VentaService ventaService;

    private Venta venta;
    private Cliente cliente;
    private Producto producto;
    private DetalleVenta detalle;

    @BeforeEach
    void setUp() {
        cliente = new Cliente();
        cliente.setIdCliente(3L);
        cliente.setActivo(true);

        producto = new Celular();
        producto.setIdProducto(9L);
        producto.setNombre("iPhone");
        producto.setStock(5);

        detalle = new DetalleVenta();
        detalle.setProducto(producto);
        detalle.setCantidad(2);
        detalle.setPrecioUnitario(1000.0);

        venta = new Venta();
        venta.setIdVenta(4L);
        venta.setCliente(cliente);
        venta.setEstado("Pendiente");
        venta.setMetodoPago("MERCADO_PAGO_CREDITO");
        venta.setTotal(2000.0);
        venta.setDetalles(List.of(detalle));
        venta.setActivo(true);

        lenient().when(ventaRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(venta));
        lenient().when(ventaRepository.save(any(Venta.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(clienteService.calcularPuntosPorMonto(anyDouble())).thenReturn(20);
    }

    @Test
    void approved_ShouldMarkSalePaidAndAwardPoints() {
        VentaResponseDTO result = ventaService.aplicarResultadoPago(
                4L, 777L, "approved", "accredited", new BigDecimal("2000.00"));

        assertThat(result.getEstado()).isEqualTo("Pagada");
        assertThat(result.getMpStatus()).isEqualTo("approved");
        assertThat(venta.getMpPaymentId()).isEqualTo(777L);
        assertThat(venta.isPuntosOtorgados()).isTrue();
        assertThat(venta.isStockRestaurado()).isFalse();
        verify(clienteService).agregarPuntos(3L, 20);
    }

    @Test
    void duplicateApproved_ShouldNotAwardPointsTwice() {
        venta.setEstado("Pagada");
        venta.setPuntosOtorgados(true);

        VentaResponseDTO result = ventaService.aplicarResultadoPago(
                4L, 777L, "approved", "accredited", new BigDecimal("2000.00"));

        assertThat(result.getEstado()).isEqualTo("Pagada");
        verify(clienteService, never()).agregarPuntos(anyLong(), anyInt());
    }

    @Test
    void repeatedApprovedWebhook_ShouldBeIdempotentAndAwardPointsOnce() {
        ventaService.aplicarResultadoPago(
                4L, 777L, "approved", "accredited", new BigDecimal("2000.00"));
        ventaService.aplicarResultadoPago(
                4L, 777L, "approved", "accredited", new BigDecimal("2000.00"));

        assertThat(venta.getEstado()).isEqualTo("Pagada");
        assertThat(venta.isPuntosOtorgados()).isTrue();
        verify(clienteService, times(1)).agregarPuntos(3L, 20);
    }

    @Test
    void rejected_ShouldRestoreStockAndNotAwardPoints() {
        VentaResponseDTO result = ventaService.aplicarResultadoPago(
                4L, 777L, "rejected", "insufficient_amount", new BigDecimal("2000.00"));

        assertThat(result.getEstado()).isEqualTo("Rechazada");
        assertThat(producto.getStock()).isEqualTo(7);
        assertThat(venta.isStockRestaurado()).isTrue();
        assertThat(venta.isPuntosOtorgados()).isFalse();
        verify(productoRepository).save(producto);
        verify(clienteService, never()).agregarPuntos(anyLong(), anyInt());
    }

    @Test
    void pending_ShouldKeepSalePending() {
        VentaResponseDTO result = ventaService.aplicarResultadoPago(
                4L, 777L, "pending", "waiting_payment", new BigDecimal("2000.00"));

        assertThat(result.getEstado()).isEqualTo("Pendiente");
        assertThat(venta.getMpStatus()).isEqualTo("pending");
        verify(productoRepository, never()).save(any());
    }

    @Test
    void manualChangeToPaid_ShouldBeRejectedForOnlineMercadoPagoSale() {
        assertThatThrownBy(() -> ventaService.cambiarEstado(4L, "Pagada"))
                .isInstanceOf(EstadoInvalidoException.class)
                .hasMessageContaining("webhook firmado");

        assertThat(venta.getEstado()).isEqualTo("Pendiente");
    }

    @Test
    void latePending_ShouldNotDowngradeDeliveredSale() {
        venta.setEstado("Entregada");
        venta.setPuntosOtorgados(true);

        VentaResponseDTO result = ventaService.aplicarResultadoPago(
                4L, 777L, "pending", "waiting_payment", new BigDecimal("2000.00"));

        assertThat(result.getEstado()).isEqualTo("Entregada");
        verify(clienteService, never()).agregarPuntos(anyLong(), anyInt());
    }

    @Test
    void approved_ShouldRejectAmountMismatch() {
        BigDecimal monto = new BigDecimal("1.00");
        assertThatThrownBy(() -> ventaService.aplicarResultadoPago(
                4L, 777L, "approved", "accredited", monto))
                .isInstanceOf(PagoMontoInvalidoException.class);

        assertThat(venta.getEstado()).isEqualTo("Pendiente");
    }
}
