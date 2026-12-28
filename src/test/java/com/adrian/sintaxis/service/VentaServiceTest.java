package com.adrian.sintaxis.service;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.dto.*;
import com.adrian.sintaxis.exception.ClienteNoEncontradoException;
import com.adrian.sintaxis.exception.EstadoInvalidoException;
import com.adrian.sintaxis.exception.ResourceNotFoundException;
import com.adrian.sintaxis.exception.UsuarioSinClienteException;
import com.adrian.sintaxis.exception.VentaCanceladaException;
import com.adrian.sintaxis.model.*;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ProductoRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("test")
class VentaServiceTest {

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

    private Cliente cliente;
    private Producto producto1;
    private Producto producto2;
    private VentaRequestDTO ventaRequestDTO;
    private Venta venta;
    private DetalleVenta detalle1;
    private DetalleVenta detalle2;

    @BeforeEach
    void setUp() {
        // Configurar cliente
        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombre("Juan");
        cliente.setApellido("Perez");
        cliente.setEmail("juan@test.com");
        cliente.setEsVip(false);
        cliente.setPuntosAcumulados(0);
        cliente.setActivo(true);

        // Configurar productos
        producto1 = new Celular();
        producto1.setIdProducto(1L);
        producto1.setNombre("iPhone 15 Pro");
        producto1.setPrecio(1199.99);
        producto1.setStock(10);
        producto1.setActivo(true);

        producto2 = new Accesorio();
        producto2.setIdProducto(2L);
        producto2.setNombre("Cable USB-C");
        producto2.setPrecio(29.99);
        producto2.setStock(20);
        producto2.setActivo(true);

        // Bloqueo pesimista del checkout: se stubbea de forma lenient para no
        // romper los tests que fallan antes de llegar al decremento de stock.
        lenient().when(productoRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(producto1));
        lenient().when(productoRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(producto2));

        // Configurar DTO de request
        ventaRequestDTO = new VentaRequestDTO();
        ventaRequestDTO.setIdCliente(1L);
        ventaRequestDTO.setEstado("Pagada");
        ventaRequestDTO.setMetodoPago("TARJETA_CREDITO");
        ventaRequestDTO.setDescuento(10.0);

        DetalleVentaRequestDTO detalleRequest1 = new DetalleVentaRequestDTO();
        detalleRequest1.setIdProducto(1L);
        detalleRequest1.setCantidad(2);

        DetalleVentaRequestDTO detalleRequest2 = new DetalleVentaRequestDTO();
        detalleRequest2.setIdProducto(2L);
        detalleRequest2.setCantidad(1);

        ventaRequestDTO.setDetalles(Arrays.asList(detalleRequest1, detalleRequest2));

        // Configurar detalles de venta
        detalle1 = new DetalleVenta();
        detalle1.setIdDetalleVenta(1L);
        detalle1.setProducto(producto1);
        detalle1.setCantidad(2);
        detalle1.setPrecioUnitario(1199.99);
        detalle1.setSubtotal(2399.98);

        detalle2 = new DetalleVenta();
        detalle2.setIdDetalleVenta(2L);
        detalle2.setProducto(producto2);
        detalle2.setCantidad(1);
        detalle2.setPrecioUnitario(29.99);
        detalle2.setSubtotal(29.99);

        // Configurar venta
        venta = new Venta();
        venta.setIdVenta(1L);
        venta.setCliente(cliente);
        venta.setFecha(LocalDateTime.now());
        venta.setEstado("Pagada");
        venta.setMetodoPago("TARJETA_CREDITO");
        venta.setSubtotal(2429.97);
        venta.setDescuento(10.0);
        venta.setTotal(2419.97);
        venta.setActivo(true);
        venta.setDetalles(Arrays.asList(detalle1, detalle2));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void autenticarComoCliente(String email) {
        var auth = new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void autenticarComoStaff(String rol) {
        var auth = new UsernamePasswordAuthenticationToken(
                "staff@test.com", null, List.of(new SimpleGrantedAuthority(rol)));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ==================== TESTS GUARDAR ====================

    @Test
    void guardar_ShouldCreateVenta_WhenValidRequest() {
        autenticarComoStaff("ROLE_EMPLEADO");
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);
        when(clienteService.calcularPuntosPorMonto(anyDouble())).thenReturn(20);
        when(clienteService.agregarPuntos(anyLong(), anyInt())).thenReturn(null);

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result).isNotNull();
        assertThat(result.getIdVenta()).isEqualTo(1L);
        assertThat(result.getEstado()).isEqualTo("Pagada");
        assertThat(result.getTotal()).isEqualTo(2419.97);
        assertThat(result.getDetalles()).hasSize(2);

        verify(clienteRepository).findById(1L);
        // Un findById por producto único, después del decremento atómico.
        verify(productoRepository, times(2)).findById(anyLong());
        verify(productoRepository).reducirStockAtomico(1L, 2);
        verify(productoRepository).reducirStockAtomico(2L, 1);
        verify(ventaRepository).save(any(Venta.class));
        verify(clienteService).agregarPuntos(eq(1L), anyInt());
    }

    @Test
    void guardar_ShouldPersistDetalleConPrecioServidorYSubtotal() {
        autenticarComoStaff("ROLE_EMPLEADO");
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(clienteService.calcularPuntosPorMonto(anyDouble())).thenReturn(20);
        when(clienteService.agregarPuntos(anyLong(), anyInt())).thenReturn(null);

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        ArgumentCaptor<Venta> captor = ArgumentCaptor.forClass(Venta.class);
        verify(ventaRepository).save(captor.capture());
        Venta guardada = captor.getValue();

        assertThat(guardada.getDetalles()).hasSize(2);
        DetalleVenta detalleCelular = guardada.getDetalles().stream()
                .filter(d -> d.getProducto().getIdProducto().equals(1L))
                .findFirst().orElseThrow();
        DetalleVenta detalleAccesorio = guardada.getDetalles().stream()
                .filter(d -> d.getProducto().getIdProducto().equals(2L))
                .findFirst().orElseThrow();

        assertThat(detalleCelular.getCantidad()).isEqualTo(2);
        assertThat(detalleCelular.getPrecioUnitario()).isEqualTo(1199.99);
        assertThat(detalleCelular.getSubtotal()).isEqualTo(2399.98);
        assertThat(detalleAccesorio.getCantidad()).isEqualTo(1);
        assertThat(detalleAccesorio.getPrecioUnitario()).isEqualTo(29.99);
        assertThat(detalleAccesorio.getSubtotal()).isEqualTo(29.99);

        assertThat(result.getDetalles()).hasSize(2);
        DetalleVentaResponseDTO respuestaCelular = result.getDetalles().stream()
                .filter(d -> d.getIdProducto().equals(1L))
                .findFirst().orElseThrow();
        assertThat(respuestaCelular.getProductoNombre()).isEqualTo("iPhone 15 Pro");
        assertThat(respuestaCelular.getPrecioUnitario()).isEqualTo(1199.99);
        assertThat(respuestaCelular.getSubtotalDetalle()).isEqualTo(2399.98);
        assertThat(respuestaCelular.getSubtotal()).isEqualTo(2399.98);
    }

    @Test
    void guardar_ShouldThrowException_WhenStaffClienteNotFound() {
        autenticarComoStaff("ROLE_EMPLEADO");
        when(clienteRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(ClienteNoEncontradoException.class)
                .hasMessageContaining("Cliente no encontrado o inactivo con id: 1");

        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void guardar_ShouldRejectAnonymousPurchase() {
        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(UsuarioSinClienteException.class)
                .hasMessageContaining("requiere iniciar sesión");

        verify(clienteRepository, never()).save(any(Cliente.class));
        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldRejectStaffWithoutIdCliente() {
        autenticarComoStaff("ROLE_ADMIN");
        ventaRequestDTO.setIdCliente(null);

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(UsuarioSinClienteException.class)
                .hasMessageContaining("Debe indicar un idCliente activo");

        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void guardar_ShouldRejectClienteWithoutActiveProfile() {
        autenticarComoCliente("sinperfil@test.com");
        when(usuarioRepository.findByEmail("sinperfil@test.com")).thenReturn(Optional.empty());
        when(clienteRepository.findFirstByEmail("sinperfil@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(UsuarioSinClienteException.class)
                .hasMessageContaining("no tiene un cliente activo asociado");

        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void guardar_ShouldAttachToAuthenticatedCliente_IgnoringPayloadId() {
        Cliente clientePropio = new Cliente();
        clientePropio.setIdCliente(2L);
        clientePropio.setNombre("Propio");
        clientePropio.setApellido("Cliente");
        clientePropio.setEmail("juan@test.com");
        clientePropio.setActivo(true);

        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(clientePropio);

        autenticarComoCliente("juan@test.com");
        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result.getIdCliente()).isEqualTo(2L);
        assertThat(result.getEstado()).isEqualTo("Pendiente");
        verify(clienteRepository, never()).findById(1L);
    }

    @Test
    void guardar_ShouldThrowException_WhenStaffClienteIsInactive() {
        autenticarComoStaff("ROLE_EMPLEADO");
        cliente.setActivo(false);
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(ClienteNoEncontradoException.class)
                .hasMessageContaining("Cliente no encontrado o inactivo con id: 1");

        verify(clienteRepository, never()).save(any(Cliente.class));
        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldThrowException_WhenProductoNotFound() {
        autenticarComoStaff("ROLE_EMPLEADO");
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Producto no encontrado con id: 1");
    }

    @Test
    void guardar_ShouldThrowException_WhenEstadoInvalido() {
        ventaRequestDTO.setEstado("INVALIDO");

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Estado inválido");
    }

    @Test
    void guardar_ShouldThrowException_WhenStockInsuficiente() {
        autenticarComoStaff("ROLE_EMPLEADO");
        producto1.setStock(1); // Stock insuficiente para 2 unidades

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        // El decremento atómico no actualiza filas cuando stock < cantidad.
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(0);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Stock insuficiente");

        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldThrowException_WhenDetallesEmpty() {
        ventaRequestDTO.setDetalles(new ArrayList<>());

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("La venta debe tener al menos un producto");
    }

    @Test
    void guardar_ShouldApplyVipDiscount_WhenClienteIsVip() {
        autenticarComoStaff("ROLE_EMPLEADO");
        cliente.setEsVip(true);
        cliente.setPuntosAcumulados(200);

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);
        when(clienteService.calcularPuntosPorMonto(anyDouble())).thenReturn(20);
        when(clienteService.agregarPuntos(anyLong(), anyInt())).thenReturn(null);

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result).isNotNull();
        // El descuento VIP se aplica en el servicio (10% adicional)
        verify(ventaRepository).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldSupportAllFivePaymentMethods() {
        autenticarComoStaff("ROLE_EMPLEADO");
        ventaRequestDTO.setEstado("Pendiente");
        producto1.setStock(100);
        producto2.setStock(100);

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(productoRepository.reducirStockAtomico(anyLong(), anyInt())).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<String> metodos = List.of(
                "EFECTIVO",
                "MERCADO_PAGO_CREDITO",
                "MERCADO_PAGO_DEBITO",
                "MERCADO_PAGO_TRANSFERENCIA",
                "MERCADO_PAGO_QR"
        );

        for (String metodo : metodos) {
            ventaRequestDTO.setMetodoPago(metodo);
            VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);
            assertThat(result.getMetodoPago()).isEqualTo(metodo);
        }

        verify(ventaRepository, times(5)).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldRejectUnknownPaymentMethodBeforeTouchingStock() {
        autenticarComoStaff("ROLE_EMPLEADO");
        ventaRequestDTO.setEstado("Pendiente");
        ventaRequestDTO.setMetodoPago("BITCOIN");
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));

        assertThatThrownBy(() -> ventaService.guardar(ventaRequestDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Método de pago inválido");

        verify(productoRepository, never()).reducirStockAtomico(anyLong(), anyInt());
        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldPersistQrPayment_WhenRoleCliente() {
        autenticarComoCliente("juan@test.com");
        ventaRequestDTO.setEstado("Pagada");
        ventaRequestDTO.setMetodoPago("MERCADO_PAGO_QR");
        producto1.setStock(10);
        producto2.setStock(20);

        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(cliente);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result).isNotNull();
        assertThat(result.getMetodoPago()).isEqualTo("MERCADO_PAGO_QR");
        assertThat(result.getIdCliente()).isEqualTo(cliente.getIdCliente());
        // El estado enviado por el cliente se ignora: la tienda crea Pendiente.
        assertThat(result.getEstado()).isEqualTo("Pendiente");
        verify(clienteService, never()).agregarPuntos(anyLong(), anyInt());
        verify(ventaRepository).save(any(Venta.class));
    }

    @Test
    void guardar_ShouldNormalizeQrAliasesToMercadoPagoQr() {
        autenticarComoCliente("juan@test.com");
        ventaRequestDTO.setEstado("Pendiente");
        producto1.setStock(100);
        producto2.setStock(100);

        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(cliente);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(productoRepository.reducirStockAtomico(anyLong(), anyInt())).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        for (String alias : List.of("QR", "PAGO_QR", "BILLETERA_QR", "  mercado_pago_qr  ")) {
            ventaRequestDTO.setMetodoPago(alias);
            VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

            assertThat(result.getMetodoPago()).isEqualTo("MERCADO_PAGO_QR");
            assertThat(result.getIdCliente()).isEqualTo(cliente.getIdCliente());
        }

        verify(ventaRepository, times(4)).save(any(Venta.class));
    }

    @Test
    void misVentas_ShouldIncludeQrVenta_WhenClienteAuthenticated() {
        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(cliente);

        Venta ventaQr = new Venta();
        ventaQr.setIdVenta(99L);
        ventaQr.setCliente(cliente);
        ventaQr.setEstado("Pendiente");
        ventaQr.setMetodoPago("MERCADO_PAGO_QR");
        ventaQr.setSubtotal(1000.0);
        ventaQr.setDescuento(0.0);
        ventaQr.setTotal(1000.0);
        ventaQr.setFecha(LocalDateTime.now());
        ventaQr.setActivo(true);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(ventaRepository.findByClienteIdCliente(1L)).thenReturn(List.of(ventaQr));

        List<VentaResponseDTO> result = ventaService.misVentas("juan@test.com");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getIdVenta()).isEqualTo(99L);
        assertThat(result.get(0).getMetodoPago()).isEqualTo("MERCADO_PAGO_QR");
        assertThat(result.get(0).getIdCliente()).isEqualTo(1L);
    }

    // ==================== TESTS DE SEGURIDAD E INTEGRIDAD ====================

    @Test
    void guardar_ShouldForcePendingAndIgnoreForgedPayload_WhenRoleCliente() {
        autenticarComoCliente("juan@test.com");
        ventaRequestDTO.setEstado("Pagada");
        ventaRequestDTO.setDescuento(9999.0);

        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(cliente);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result.getEstado()).isEqualTo("Pendiente");
        assertThat(result.getDescuento()).isZero();
        assertThat(result.getTotal()).isEqualTo(2429.97);
        verify(clienteService, never()).agregarPuntos(anyLong(), anyInt());
    }

    @Test
    void guardar_ShouldApplyVipDiscountServerSide_WhenClienteIsVip() {
        autenticarComoCliente("juan@test.com");
        cliente.setEsVip(true);
        ventaRequestDTO.setEstado("Pagada");
        ventaRequestDTO.setDescuento(9999.0);

        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(cliente);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(productoRepository.reducirStockAtomico(1L, 2)).thenReturn(1);
        when(productoRepository.reducirStockAtomico(2L, 1)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto2));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result.getEstado()).isEqualTo("Pendiente");
        // 10% VIP sobre 2429.97; el descuento del navegador se ignora.
        assertThat(result.getDescuento()).isCloseTo(242.997, within(0.001));
        assertThat(result.getTotal()).isCloseTo(2186.973, within(0.001));
    }

    @Test
    void guardar_ShouldAggregateDuplicateLineItems_BeforeStockValidation() {
        autenticarComoStaff("ROLE_EMPLEADO");
        ventaRequestDTO.setEstado("Pendiente");
        ventaRequestDTO.setDescuento(0.0);

        DetalleVentaRequestDTO lineaA = new DetalleVentaRequestDTO();
        lineaA.setIdProducto(1L);
        lineaA.setCantidad(1);
        DetalleVentaRequestDTO lineaB = new DetalleVentaRequestDTO();
        lineaB.setIdProducto(1L);
        lineaB.setCantidad(3);
        ventaRequestDTO.setDetalles(Arrays.asList(lineaA, lineaB));

        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(productoRepository.reducirStockAtomico(1L, 4)).thenReturn(1);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(producto1));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VentaResponseDTO result = ventaService.guardar(ventaRequestDTO);

        assertThat(result.getDetalles()).hasSize(1);
        assertThat(result.getDetalles().get(0).getCantidad()).isEqualTo(4);
        verify(productoRepository).reducirStockAtomico(1L, 4);
        verify(productoRepository, times(1)).findById(1L);
    }

    @Test
    void aplicarTransicionEstado_ShouldNotThrow_WhenLegacySaleHasNoCliente() {
        venta.setCliente(null);
        venta.setEstado("Pendiente");
        venta.setMetodoPago("EFECTIVO");
        when(ventaRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);

        VentaResponseDTO result = ventaService.cambiarEstado(1L, "Pagada");

        assertThat(result.getEstado()).isEqualTo("Pagada");
        verify(clienteService, never()).agregarPuntos(anyLong(), anyInt());
        verify(clienteService, never()).restarPuntos(anyLong(), anyInt());
    }

    // ==================== TESTS BUSCAR POR ID ====================

    @Test
    void buscarPorId_ShouldReturnVenta_WhenExists() {
        when(ventaRepository.findById(1L)).thenReturn(Optional.of(venta));

        Optional<VentaResponseDTO> result = ventaService.buscarPorId(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getIdVenta()).isEqualTo(1L);
        assertThat(result.get().getEstado()).isEqualTo("Pagada");
    }

    @Test
    void buscarPorId_ShouldThrowException_WhenNotFound() {
        when(ventaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.buscarPorId(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Venta no encontrada con id: 99");
    }

    // ==================== TESTS LISTAR TODOS ====================

    @Test
    void listarTodos_ShouldReturnListOfVentas() {
        when(ventaRepository.findAllWithDetalles()).thenReturn(Arrays.asList(venta));

        List<VentaResponseDTO> result = ventaService.listarTodos();

        assertThat(result)
                .isNotNull()
                .hasSize(1);
        assertThat(result.get(0).getIdVenta()).isEqualTo(1L);
    }

    @Test
    void listarTodos_ShouldReturnEmptyList_WhenNoVentas() {
        when(ventaRepository.findAllWithDetalles()).thenReturn(new ArrayList<>());

        List<VentaResponseDTO> result = ventaService.listarTodos();

        assertThat(result)
                .isNotNull()
                .isEmpty();
    }

    // ==================== TESTS ACTUALIZAR ====================

    @Test
    void actualizar_ShouldUpdateVenta_WhenValid() {
        venta.setEstado("Pendiente");
        VentaRequestDTO updateDTO = new VentaRequestDTO();
        updateDTO.setMetodoPago("EFECTIVO");
        updateDTO.setDescuento(15.0);

        when(ventaRepository.findById(1L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);

        VentaResponseDTO result = ventaService.actualizar(1L, updateDTO);

        assertThat(result).isNotNull();
        assertThat(result.getIdVenta()).isEqualTo(1L);
        verify(ventaRepository).save(any(Venta.class));
    }

    @Test
    void actualizar_ShouldThrowException_WhenVentaPagada() {
        venta.setEstado("Pagada");
        when(ventaRepository.findById(1L)).thenReturn(Optional.of(venta));

        VentaRequestDTO dto = new VentaRequestDTO();
        dto.setMetodoPago("EFECTIVO");

        assertThatThrownBy(() -> ventaService.actualizar(1L, dto))
                .isInstanceOf(EstadoInvalidoException.class)
                .hasMessageContaining("Solo se pueden modificar ventas Pendientes");

        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void actualizar_ShouldThrowException_WhenVentaNotFound() {
        when(ventaRepository.findById(99L)).thenReturn(Optional.empty());
        VentaRequestDTO dto = new VentaRequestDTO(); // ✅ Crear DTO fuera de la lambda
        assertThatThrownBy(() -> ventaService.actualizar(99L, dto))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Venta no encontrada con id: 99");
    }

    @Test
    void actualizar_ShouldThrowException_WhenVentaCancelada() {
        venta.setEstado("Cancelada");
        when(ventaRepository.findById(1L)).thenReturn(Optional.of(venta));
        VentaRequestDTO dto = new VentaRequestDTO(); // ✅ Crear DTO fuera de la lambda
        assertThatThrownBy(() -> ventaService.actualizar(1L, dto))
                .isInstanceOf(VentaCanceladaException.class)
                .hasMessageContaining("No se puede modificar una venta cancelada");
    }

    // ==================== TESTS ELIMINAR ====================

    @Test
    void eliminar_ShouldSoftDeleteVenta_WhenExists() {
        when(ventaRepository.findById(1L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);

        ventaService.eliminar(1L);

        assertThat(venta.isActivo()).isFalse();
        verify(ventaRepository).save(venta);
    }

    @Test
    void eliminar_ShouldThrowException_WhenVentaNotFound() {
        when(ventaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.eliminar(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Venta no encontrada con id: 99");
    }

    // ==================== TESTS MIS VENTAS ====================

    @Test
    void misVentas_ShouldReturnVentas_WhenUserExists() {
        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(cliente);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(ventaRepository.findByClienteIdCliente(1L)).thenReturn(Arrays.asList(venta));

        List<VentaResponseDTO> result = ventaService.misVentas("juan@test.com");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getIdVenta()).isEqualTo(1L);
    }

    @Test
    void misVentas_ShouldFallbackToActiveCliente_WhenUsuarioClienteIsInactive() {
        Cliente inactivo = new Cliente();
        inactivo.setIdCliente(1L);
        inactivo.setEmail("juan@test.com");
        inactivo.setActivo(false);

        Cliente activo = new Cliente();
        activo.setIdCliente(2L);
        activo.setEmail("juan@test.com");
        activo.setActivo(true);

        Usuario usuario = new Usuario();
        usuario.setEmail("juan@test.com");
        usuario.setCliente(inactivo);

        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(clienteRepository.findFirstByEmail("juan@test.com")).thenReturn(Optional.of(activo));
        when(ventaRepository.findByClienteIdCliente(2L)).thenReturn(List.of(venta));

        List<VentaResponseDTO> result = ventaService.misVentas("juan@test.com");

        assertThat(result).hasSize(1);
        verify(ventaRepository).findByClienteIdCliente(2L);
    }

    @Test
    void misVentas_ShouldThrowException_WhenUserNotFound() {
        when(usuarioRepository.findByEmail("noexiste@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.misVentas("noexiste@test.com"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Usuario no encontrado");
    }

    @Test
    void misVentas_ShouldThrowException_WhenUserHasNoCliente() {
        Usuario usuario = new Usuario();
        usuario.setEmail("sincliente@test.com");
        usuario.setCliente(null);

        when(usuarioRepository.findByEmail("sincliente@test.com")).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> ventaService.misVentas("sincliente@test.com"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("El usuario no tiene un cliente asociado");
    }

    // ==================== TESTS CAMBIAR ESTADO ====================

    @Test
    void cambiarEstado_ShouldUpdateEstado_WhenValid() {
        when(ventaRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);

        VentaResponseDTO result = ventaService.cambiarEstado(1L, "Entregada");

        assertThat(result).isNotNull();
        assertThat(result.getEstado()).isEqualTo("Entregada");
        verify(ventaRepository).save(venta);
    }

    @Test
    void cambiarEstado_ShouldThrowException_WhenEstadoInvalido() {
        assertThatThrownBy(() -> ventaService.cambiarEstado(1L, "INVALIDO"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Estado inválido");
    }

    @Test
    void cambiarEstado_ShouldThrowException_WhenVentaNotFound() {
        when(ventaRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ventaService.cambiarEstado(99L, "Pagada"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Venta no encontrada con id: 99");
    }

    @Test
    void cambiarEstado_ShouldThrowException_WhenVentaCancelada() {
        venta.setEstado("Cancelada");
        when(ventaRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(venta));

        assertThatThrownBy(() -> ventaService.cambiarEstado(1L, "Pagada"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("No se puede cambiar el estado de una venta cancelada");
    }

    @Test
    void cambiarEstado_ShouldReturnStock_WhenEstadoIsCancelada() {
        venta.setEstado("Pagada");
        when(ventaRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenReturn(venta);
        when(clienteService.calcularPuntosPorMonto(anyDouble())).thenReturn(20);
        when(clienteService.restarPuntos(anyLong(), anyInt())).thenReturn(null);

        VentaResponseDTO result = ventaService.cambiarEstado(1L, "Cancelada");

        assertThat(result).isNotNull();
        assertThat(result.getEstado()).isEqualTo("Cancelada");
        verify(productoRepository, times(2)).save(any(Producto.class));
        verify(clienteService).restarPuntos(eq(1L), anyInt());
    }

    // ==================== TESTS BUSCAR POR CLIENTE ====================

    @Test
    void buscarPorCliente_ShouldReturnVentas() {
        when(ventaRepository.findByClienteIdCliente(1L)).thenReturn(Arrays.asList(venta));

        List<VentaResponseDTO> result = ventaService.buscarPorCliente(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getIdVenta()).isEqualTo(1L);
    }

    @Test
    void buscarPorCliente_ShouldReturnEmpty_WhenNoVentas() {
        when(ventaRepository.findByClienteIdCliente(99L)).thenReturn(new ArrayList<>());

        List<VentaResponseDTO> result = ventaService.buscarPorCliente(99L);

        assertThat(result).isEmpty();
    }

    // ==================== TESTS BUSCAR POR ESTADO ====================

    @Test
    void buscarPorEstado_ShouldReturnVentas() {
        when(ventaRepository.findByEstado("Pagada")).thenReturn(Arrays.asList(venta));

        List<VentaResponseDTO> result = ventaService.buscarPorEstado("Pagada");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getEstado()).isEqualTo("Pagada");
    }

    @Test
    void buscarPorEstado_ShouldThrowException_WhenEstadoInvalido() {
        assertThatThrownBy(() -> ventaService.buscarPorEstado("INVALIDO"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Estado inválido");
    }

    // ==================== TESTS BUSCAR POR RANGO FECHAS ====================

    @Test
    void buscarPorRangoFechas_ShouldReturnVentas() {
        LocalDateTime desde = LocalDateTime.now().minusDays(7);
        LocalDateTime hasta = LocalDateTime.now();

        when(ventaRepository.findByFechaBetween(desde, hasta)).thenReturn(Arrays.asList(venta));

        List<VentaResponseDTO> result = ventaService.buscarPorRangoFechas(desde, hasta);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getIdVenta()).isEqualTo(1L);
    }

    @Test
    void buscarPorRangoFechas_ShouldThrowException_WhenDesdeAfterHasta() {
        LocalDateTime desde = LocalDateTime.now();
        LocalDateTime hasta = LocalDateTime.now().minusDays(1);

        assertThatThrownBy(() -> ventaService.buscarPorRangoFechas(desde, hasta))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("La fecha 'desde' no puede ser posterior a 'hasta'");
    }

    // ==================== TESTS TOTAL RECAUDADO ====================

    @Test
    void totalRecaudado_ShouldReturnTotal() {
        LocalDateTime desde = LocalDateTime.now().minusDays(30);
        LocalDateTime hasta = LocalDateTime.now();

        when(ventaRepository.totalRecaudadoEntreFechas(desde, hasta)).thenReturn(5000.0);

        Double result = ventaService.totalRecaudado(desde, hasta);

        assertThat(result).isEqualTo(5000.0);
    }

    @Test
    void totalRecaudado_ShouldThrowException_WhenDesdeAfterHasta() {
        LocalDateTime desde = LocalDateTime.now();
        LocalDateTime hasta = LocalDateTime.now().minusDays(1);

        assertThatThrownBy(() -> ventaService.totalRecaudado(desde, hasta))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("La fecha 'desde' no puede ser posterior a 'hasta'");
    }

    // ==================== TESTS VENTAS POR ESTADO ====================

    @Test
    void ventasPorEstado_ShouldReturnMap() {
        List<Object[]> mockResult = Arrays.asList(
                new Object[]{"Pagada", 5L},
                new Object[]{"Pendiente", 3L},
                new Object[]{"Entregada", 2L}
        );

        when(ventaRepository.contarPorEstado()).thenReturn(mockResult);
        Map<String, Long> result = ventaService.ventasPorEstado();
        assertThat(result)
                .hasSize(3)
                .containsEntry("Pagada", 5L)
                .containsEntry("Pendiente", 3L)
                .containsEntry("Entregada", 2L);
    }

    @Test
    void toDTO_ShouldHandleNullClienteAndDetallesAndProducto() {
        Venta ventaNula = new Venta();
        ventaNula.setIdVenta(10L);
        ventaNula.setCliente(null);
        ventaNula.setDetalles(null);

        when(ventaRepository.findById(10L)).thenReturn(Optional.of(ventaNula));

        Optional<VentaResponseDTO> result = ventaService.buscarPorId(10L);
        assertThat(result).isPresent();
        assertThat(result.get().getIdCliente()).isNull();
        assertThat(result.get().getNombreCliente()).isNull();
        assertThat(result.get().getDetalles()).isEmpty();

        // Test con detalle con producto nulo
        DetalleVenta detalleNulo = new DetalleVenta();
        detalleNulo.setIdDetalleVenta(5L);
        detalleNulo.setProducto(null);
        detalleNulo.setCantidad(1);
        detalleNulo.setPrecioUnitario(100.0);

        Venta ventaDetalleNulo = new Venta();
        ventaDetalleNulo.setIdVenta(11L);
        ventaDetalleNulo.setCliente(cliente);
        ventaDetalleNulo.setDetalles(Arrays.asList(detalleNulo, null));

        when(ventaRepository.findById(11L)).thenReturn(Optional.of(ventaDetalleNulo));

        Optional<VentaResponseDTO> result2 = ventaService.buscarPorId(11L);
        assertThat(result2).isPresent();
        assertThat(result2.get().getDetalles()).hasSize(1);
        assertThat(result2.get().getDetalles().get(0).getIdProducto()).isNull();
        assertThat(result2.get().getDetalles().get(0).getNombreProducto()).isNull();
    }

    // ==================== TESTS TOP CLIENTES ====================

    @Test
    void topClientes_ShouldReturnList() {
        List<Object[]> mockResult = Arrays.asList(
                new Object[]{1L, "Juan", "Perez", 5L, 5000.0},
                new Object[]{2L, "Maria", "Lopez", 3L, 3000.0}
        );

        when(ventaRepository.topClientes()).thenReturn(mockResult);

        List<ReporteVentaDTO> result = ventaService.topClientes();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getEtiqueta()).isEqualTo("Juan Perez");
        assertThat(result.get(0).getValor()).isInstanceOf(Map.class);
    }
}