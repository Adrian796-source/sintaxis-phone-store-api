package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.MercadoPagoPreferenceRequestDTO;
import com.adrian.sintaxis.dto.MercadoPagoPreferenceResponseDTO;
import com.adrian.sintaxis.dto.VentaResponseDTO;
import com.adrian.sintaxis.exception.EstadoInvalidoException;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.DetalleVenta;
import com.adrian.sintaxis.model.Producto;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.adrian.sintaxis.service.mercadopago.MercadoPagoGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("test")
class MercadoPagoServiceTest {

    @Mock
    private VentaRepository ventaRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private MercadoPagoGateway mercadoPagoGateway;
    @Mock
    private IVentaService ventaService;
    @Mock
    private org.springframework.core.env.Environment environment;

    @InjectMocks
    private MercadoPagoService mercadoPagoService;

    private Venta venta;
    private Cliente cliente;

    @BeforeEach
    void setUp() {
        cliente = new Cliente();
        cliente.setIdCliente(7L);
        cliente.setNombre("Cliente");
        cliente.setActivo(true);

        Usuario usuario = new Usuario();
        usuario.setEmail("cliente@test.com");
        usuario.setCliente(cliente);

        Producto producto = new Celular();
        producto.setIdProducto(10L);
        producto.setNombre("Galaxy S24");
        producto.setPrecio(1000.0);

        DetalleVenta detalle = new DetalleVenta();
        detalle.setProducto(producto);
        detalle.setCantidad(1);
        detalle.setPrecioUnitario(1000.0);

        venta = new Venta();
        venta.setIdVenta(1L);
        venta.setCliente(cliente);
        venta.setEstado("Pendiente");
        venta.setMetodoPago("MERCADO_PAGO_CREDITO");
        venta.setTotal(1000.0);
        venta.setActivo(true);
        venta.setDetalles(List.of(detalle));

        ReflectionTestUtils.setField(mercadoPagoService, "accessToken", "TEST-token");
        ReflectionTestUtils.setField(mercadoPagoService, "notificationUrl",
                "https://tienda.example/api/webhooks/mercadopago");
        ReflectionTestUtils.setField(mercadoPagoService, "frontendBaseUrl", "https://tienda.example");
        ReflectionTestUtils.setField(mercadoPagoService, "statementDescriptor", "SINTAXIS");
        ReflectionTestUtils.setField(mercadoPagoService, "currencyId", "ARS");

        lenient().when(ventaRepository.findById(1L)).thenReturn(Optional.of(venta));
        lenient().when(usuarioRepository.findByEmail("cliente@test.com")).thenReturn(Optional.of(usuario));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "cliente@test.com", null,
                        List.of(new SimpleGrantedAuthority("ROLE_CLIENTE"))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void crearPreferencia_ShouldUseServerSidePricesAndSandboxUrl() {
        when(mercadoPagoGateway.crearPreferencia(any())).thenReturn(
                new MercadoPagoGateway.PreferenceResult(
                        "pref-123", "https://prod.checkout", "https://sandbox.checkout"));

        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        MercadoPagoPreferenceResponseDTO response = mercadoPagoService.crearPreferencia(dto);

        ArgumentCaptor<MercadoPagoGateway.PreferenceCommand> captor =
                ArgumentCaptor.forClass(MercadoPagoGateway.PreferenceCommand.class);
        verify(mercadoPagoGateway).crearPreferencia(captor.capture());
        MercadoPagoGateway.PreferenceCommand command = captor.getValue();

        assertThat(command.externalReference()).isEqualTo("SINTAXIS-1");
        assertThat(command.notificationUrl()).isEqualTo("https://tienda.example/api/webhooks/mercadopago");
        assertThat(command.items()).hasSize(1);
        assertThat(command.items().get(0).unitPrice()).isEqualByComparingTo(new BigDecimal("1000.0"));
        assertThat(response.getPreferenceId()).isEqualTo("pref-123");
        assertThat(response.getInitPoint()).isEqualTo("https://sandbox.checkout");
        assertThat(venta.getMpPreferenceId()).isEqualTo("pref-123");
        verify(ventaRepository).save(venta);
    }

    @Test
    void crearPreferencia_ShouldUseConfiguredBackUrlsForReturnLinks() {
        ReflectionTestUtils.setField(mercadoPagoService, "backUrl", "https://back.sintaxis.example/");
        when(mercadoPagoGateway.crearPreferencia(any())).thenReturn(
                new MercadoPagoGateway.PreferenceResult(
                        "pref-back", "https://prod.checkout", "https://sandbox.checkout"));

        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        mercadoPagoService.crearPreferencia(dto);

        ArgumentCaptor<MercadoPagoGateway.PreferenceCommand> captor =
                ArgumentCaptor.forClass(MercadoPagoGateway.PreferenceCommand.class);
        verify(mercadoPagoGateway).crearPreferencia(captor.capture());
        MercadoPagoGateway.PreferenceCommand command = captor.getValue();
        assertThat(command.successUrl())
                .isEqualTo("https://back.sintaxis.example/?pago=mercadopago&estado=success&venta=1");
        assertThat(command.pendingUrl())
                .isEqualTo("https://back.sintaxis.example/?pago=mercadopago&estado=pending&venta=1");
        assertThat(command.failureUrl())
                .isEqualTo("https://back.sintaxis.example/?pago=mercadopago&estado=failure&venta=1");
    }

    @Test
    void crearPreferencia_ShouldChargeDiscountedTotalWithSummaryItem() {
        venta.setDescuento(100.0);
        venta.setTotal(900.0);
        when(mercadoPagoGateway.crearPreferencia(any())).thenReturn(
                new MercadoPagoGateway.PreferenceResult(
                        "pref-desc", "https://prod.checkout", "https://sandbox.checkout"));

        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        mercadoPagoService.crearPreferencia(dto);

        ArgumentCaptor<MercadoPagoGateway.PreferenceCommand> captor =
                ArgumentCaptor.forClass(MercadoPagoGateway.PreferenceCommand.class);
        verify(mercadoPagoGateway).crearPreferencia(captor.capture());

        assertThat(captor.getValue().items()).hasSize(1);
        assertThat(captor.getValue().items().get(0).unitPrice())
                .isEqualByComparingTo(new BigDecimal("900.0"));
    }

    @Test
    void crearPreferencia_ShouldRejectSaleFromAnotherClient() {
        Cliente otroCliente = new Cliente();
        otroCliente.setIdCliente(99L);
        otroCliente.setActivo(true);
        Usuario otroUsuario = new Usuario();
        otroUsuario.setEmail("cliente@test.com");
        otroUsuario.setCliente(otroCliente);
        when(usuarioRepository.findByEmail("cliente@test.com")).thenReturn(Optional.of(otroUsuario));

        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        assertThatThrownBy(() -> mercadoPagoService.crearPreferencia(dto))
                .isInstanceOf(AccessDeniedException.class);

        verify(mercadoPagoGateway, never()).crearPreferencia(any());
    }

    @Test
    void crearPreferencia_ShouldRejectOfflinePaymentMethod() {
        venta.setMetodoPago("EFECTIVO");
        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        assertThatThrownBy(() -> mercadoPagoService.crearPreferencia(dto))
                .isInstanceOf(EstadoInvalidoException.class);

        verify(mercadoPagoGateway, never()).crearPreferencia(any());
    }

    @Test
    void crearPreferencia_ShouldRejectNonPendingSale() {
        venta.setEstado("Cancelada");
        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        assertThatThrownBy(() -> mercadoPagoService.crearPreferencia(dto))
                .isInstanceOf(EstadoInvalidoException.class)
                .hasMessageContaining("Pendiente");

        verify(mercadoPagoGateway, never()).crearPreferencia(any());
    }

    @Test
    void simularPago_ShouldFailInProdProfileEvenIfSimulationFlagIsOn() {
        ReflectionTestUtils.setField(mercadoPagoService, "simulationEnabled", true);
        when(environment.acceptsProfiles(any(org.springframework.core.env.Profiles.class)))
                .thenReturn(true);

        assertThatThrownBy(() -> mercadoPagoService.simularPago(1L, true))
                .isInstanceOf(EstadoInvalidoException.class);
        verifyNoInteractions(ventaService);
    }

    @Test
    void estaConfigurado_ShouldBeTrueWhenSimulationIsEnabled() {
        ReflectionTestUtils.setField(mercadoPagoService, "accessToken", "");
        ReflectionTestUtils.setField(mercadoPagoService, "simulationEnabled", true);

        assertThat(mercadoPagoService.estaConfigurado()).isTrue();
        assertThat(mercadoPagoService.esSimulacion()).isTrue();
    }

    @Test
    void simularPago_ShouldUseSameStateMachineAsWebhook() {
        ReflectionTestUtils.setField(mercadoPagoService, "simulationEnabled", true);
        VentaResponseDTO respuesta = new VentaResponseDTO();
        respuesta.setEstado("Pagada");
        when(ventaService.aplicarResultadoPago(
                eq(1L), eq(900000001L), eq("approved"), eq("simulated_approved"), any()))
                .thenReturn(respuesta);

        VentaResponseDTO result = mercadoPagoService.simularPago(1L, true);

        assertThat(result.getEstado()).isEqualTo("Pagada");
        verify(ventaService).aplicarResultadoPago(
                eq(1L), eq(900000001L), eq("approved"), eq("simulated_approved"), any());
    }

    @Test
    void simularPago_ShouldFailWhenSimulationIsDisabled() {
        ReflectionTestUtils.setField(mercadoPagoService, "simulationEnabled", false);

        assertThatThrownBy(() -> mercadoPagoService.simularPago(1L, true))
                .isInstanceOf(EstadoInvalidoException.class);
        verifyNoInteractions(ventaService);
    }

    @Test
    void cancelarVentaPorFalloPago_ShouldCancelPendingSale() {
        mercadoPagoService.cancelarVentaPorFalloPago(1L);

        verify(ventaService).cambiarEstado(1L, "Cancelada");
    }

    @Test
    void crearPreferencia_ShouldReusePendingPreferenceWithoutCallingGatewayAgain() {
        venta.setMpPreferenceId("pref-existente");
        venta.setMpInitPoint("https://prod.checkout");
        venta.setMpSandboxInitPoint("https://sandbox.checkout");

        MercadoPagoPreferenceRequestDTO dto = new MercadoPagoPreferenceRequestDTO();
        dto.setIdVenta(1L);

        MercadoPagoPreferenceResponseDTO response = mercadoPagoService.crearPreferencia(dto);

        assertThat(response.getPreferenceId()).isEqualTo("pref-existente");
        assertThat(response.getInitPoint()).isEqualTo("https://sandbox.checkout");
        verifyNoInteractions(mercadoPagoGateway);
    }
}
