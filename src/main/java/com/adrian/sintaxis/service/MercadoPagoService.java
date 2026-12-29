package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.MercadoPagoPreferenceRequestDTO;
import com.adrian.sintaxis.dto.MercadoPagoPreferenceResponseDTO;
import com.adrian.sintaxis.dto.VentaResponseDTO;
import com.adrian.sintaxis.exception.EstadoInvalidoException;
import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.adrian.sintaxis.exception.VentaNoEncontradaException;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.DetalleVenta;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.adrian.sintaxis.service.mercadopago.MercadoPagoGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class MercadoPagoService {

    private static final String ESTADO_PENDIENTE = "Pendiente";
    private static final String PREFIJO_REFERENCIA = "SINTAXIS-";
    private static final Set<String> METODOS_ONLINE = Set.of(
            "MERCADO_PAGO_CREDITO",
            "MERCADO_PAGO_DEBITO",
            "MERCADO_PAGO_QR");

    private final VentaRepository ventaRepository;
    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final MercadoPagoGateway mercadoPagoGateway;
    private final IVentaService ventaService;
    private final Environment environment;

    @Value("${mercadopago.access.token:}")
    private String accessToken;

    @Value("${mercadopago.simulation.enabled:false}")
    private boolean simulationEnabled;

    @Value("${mercadopago.notification.url:}")
    private String notificationUrl;

    @Value("${mercadopago.back.url:}")
    private String backUrl;

    @Value("${mercadopago.public.url:}")
    private String publicUrl;

    @Value("${mercadopago.frontend.base-url:http://localhost:8080}")
    private String frontendBaseUrl;

    @Value("${mercadopago.statement.descriptor:SINTAXIS}")
    private String statementDescriptor;

    @Value("${mercadopago.currency:ARS}")
    private String currencyId;

    @Transactional
    public MercadoPagoPreferenceResponseDTO crearPreferencia(MercadoPagoPreferenceRequestDTO dto) {
        Venta venta = ventaRepository.findById(dto.getIdVenta())
                .filter(Venta::isActivo)
                .orElseThrow(() -> new VentaNoEncontradaException(
                        "Venta no encontrada con id: " + dto.getIdVenta()));

        validarMetodoOnline(venta);
        validarPropietario(venta);

        // Solo una venta Pendiente puede generar un checkout. Una venta ya
        // pagada, cancelada o rechazada no debe volver a cobrarse.
        if (!ESTADO_PENDIENTE.equals(venta.getEstado())) {
            throw new EstadoInvalidoException(
                    "Solo se puede generar un pago para una venta Pendiente. Estado actual: "
                            + venta.getEstado());
        }

        // Idempotencia básica: mientras la venta siga pendiente reutilizamos la
        // preferencia ya creada para no duplicar cobros ni preferencias.
        if (StringUtils.hasText(venta.getMpPreferenceId())
                && StringUtils.hasText(venta.getMpInitPoint())) {
            return construirRespuesta(venta);
        }

        if (venta.getDetalles() == null || venta.getDetalles().isEmpty()) {
            throw new EstadoInvalidoException("La venta no tiene productos para cobrar");
        }
        if (!StringUtils.hasText(notificationUrl)) {
            throw new MercadoPagoIntegrationException(
                    "Mercado Pago no está configurado: falta MP_NOTIFICATION_URL");
        }

        List<MercadoPagoGateway.PreferenceItem> items = construirItems(venta);

        String baseUrl = resolverUrlBaseBackUrls();
        String referenciaExterna = externalReference(venta.getIdVenta());

        MercadoPagoGateway.PreferenceCommand command = new MercadoPagoGateway.PreferenceCommand(
                venta.getIdVenta(),
                referenciaExterna,
                notificationUrl,
                baseUrl + "/?pago=mercadopago&estado=success&venta=" + venta.getIdVenta(),
                baseUrl + "/?pago=mercadopago&estado=pending&venta=" + venta.getIdVenta(),
                baseUrl + "/?pago=mercadopago&estado=failure&venta=" + venta.getIdVenta(),
                statementDescriptor,
                items);

        MercadoPagoGateway.PreferenceResult result = mercadoPagoGateway.crearPreferencia(command);

        venta.setMpPreferenceId(result.preferenceId());
        venta.setMpInitPoint(result.initPoint());
        venta.setMpSandboxInitPoint(result.sandboxInitPoint());
        ventaRepository.save(venta);

        return construirRespuesta(venta);
    }

    public boolean estaConfigurado() {
        return simulationEnabled || StringUtils.hasText(accessToken);
    }

    public boolean esSimulacion() {
        return simulationEnabled;
    }

    /**
     * Simula la confirmación server-side de Mercado Pago SOLO en desarrollo local.
     * Reutiliza exactamente la misma máquina de estados que usa el webhook real.
     */
    @Transactional
    public VentaResponseDTO simularPago(Long idVenta, boolean aprobado) {
        if (!simulationEnabled) {
            throw new EstadoInvalidoException(
                    "La simulación de Mercado Pago está deshabilitada. "
                            + "Configurá MP_SIMULATION_ENABLED=true y reiniciá el backend.");
        }
        if (environment.acceptsProfiles(Profiles.of("prod", "docker"))) {
            throw new EstadoInvalidoException(
                    "La simulación de Mercado Pago solo está permitida en desarrollo local. "
                            + "Usá Checkout Pro real.");
        }

        Venta venta = ventaRepository.findById(idVenta)
                .filter(Venta::isActivo)
                .orElseThrow(() -> new VentaNoEncontradaException(
                        "Venta no encontrada con id: " + idVenta));

        validarMetodoOnline(venta);
        validarPropietario(venta);

        if (!ESTADO_PENDIENTE.equals(venta.getEstado())) {
            throw new EstadoInvalidoException(
                    "Solo se puede simular el pago de una venta Pendiente");
        }

        Long paymentIdSimulado = 900000000L + idVenta;
        BigDecimal monto = BigDecimal.valueOf(venta.getTotal() != null ? venta.getTotal() : 0.0);
        return ventaService.aplicarResultadoPago(
                idVenta,
                paymentIdSimulado,
                aprobado ? "approved" : "rejected",
                aprobado ? "simulated_approved" : "simulated_rejected",
                monto);
    }

    /**
     * Compensación: si la creación de la preferencia falla después de crear la
     * venta, se cancela para devolver el stock reservado.
     */
    public void cancelarVentaPorFalloPago(Long idVenta) {
        try {
            ventaRepository.findById(idVenta).ifPresent(venta -> {
                if (ESTADO_PENDIENTE.equals(venta.getEstado())) {
                    ventaService.cambiarEstado(idVenta, "Cancelada");
                }
            });
        } catch (RuntimeException ex) {
            log.warn("No se pudo compensar la venta {} tras fallar Mercado Pago: {}",
                    idVenta, ex.getMessage());
        }
    }

    public static String externalReference(Long idVenta) {
        return PREFIJO_REFERENCIA + idVenta;
    }

    public static Long idVentaDesdeReferencia(String externalReference) {
        if (!StringUtils.hasText(externalReference) || !externalReference.startsWith(PREFIJO_REFERENCIA)) {
            return null;
        }
        try {
            return Long.valueOf(externalReference.substring(PREFIJO_REFERENCIA.length()));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private List<MercadoPagoGateway.PreferenceItem> construirItems(Venta venta) {
        double subtotal = venta.getDetalles().stream()
                .mapToDouble(d -> (d.getPrecioUnitario() != null ? d.getPrecioUnitario() : 0.0)
                        * d.getCantidad())
                .sum();
        double total = venta.getTotal() != null ? venta.getTotal() : subtotal;

        // Si hay descuentos, el monto de la preferencia debe coincidir exactamente
        // con el total validado server-side. En ese caso se usa un ítem resumen.
        if (Math.abs(subtotal - total) >= 0.01) {
            return List.of(new MercadoPagoGateway.PreferenceItem(
                    String.valueOf(venta.getIdVenta()),
                    "Compra Sintaxis #" + venta.getIdVenta(),
                    1,
                    BigDecimal.valueOf(total),
                    currencyId));
        }

        return venta.getDetalles().stream()
                .map(this::toPreferenceItem)
                .toList();
    }

    private MercadoPagoGateway.PreferenceItem toPreferenceItem(DetalleVenta detalle) {
        if (detalle == null || detalle.getProducto() == null) {
            throw new EstadoInvalidoException("La venta contiene un detalle sin producto válido");
        }
        String titulo = StringUtils.hasText(detalle.getProducto().getNombre())
                ? detalle.getProducto().getNombre()
                : "Producto #" + detalle.getProducto().getIdProducto();
        BigDecimal precio = BigDecimal.valueOf(
                detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : 0.0);
        return new MercadoPagoGateway.PreferenceItem(
                String.valueOf(detalle.getProducto().getIdProducto()),
                titulo,
                detalle.getCantidad(),
                precio,
                currencyId);
    }

    private MercadoPagoPreferenceResponseDTO construirRespuesta(Venta venta) {
        String checkoutUrl = venta.getMpInitPoint();
        if (StringUtils.hasText(accessToken)
                && accessToken.startsWith("TEST-")
                && StringUtils.hasText(venta.getMpSandboxInitPoint())) {
            checkoutUrl = venta.getMpSandboxInitPoint();
        }

        MercadoPagoPreferenceResponseDTO response = new MercadoPagoPreferenceResponseDTO();
        response.setPreferenceId(venta.getMpPreferenceId());
        response.setInitPoint(checkoutUrl);
        response.setSandboxInitPoint(venta.getMpSandboxInitPoint());
        response.setIdVenta(venta.getIdVenta());
        response.setTotal(venta.getTotal());
        return response;
    }

    private void validarMetodoOnline(Venta venta) {
        String metodo = venta.getMetodoPago() == null
                ? ""
                : venta.getMetodoPago().trim().toUpperCase(Locale.ROOT);
        if (!METODOS_ONLINE.contains(metodo)) {
            throw new EstadoInvalidoException(
                    "El método de pago no corresponde a un checkout online de Mercado Pago");
        }
    }

    private void validarPropietario(Venta venta) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Se requiere una sesión autenticada");
        }

        boolean esCliente = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));
        boolean esStaff = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())
                        || "ROLE_EMPLEADO".equals(a.getAuthority()));

        if (esStaff) {
            return;
        }
        if (!esCliente) {
            throw new AccessDeniedException("Rol no autorizado para iniciar un pago");
        }

        Cliente clientePropio = usuarioRepository.findByEmail(auth.getName())
                .map(Usuario::getCliente)
                .filter(c -> c != null && c.isActivo())
                .orElseGet(() -> clienteRepository.findFirstByEmail(auth.getName())
                        .filter(Cliente::isActivo)
                        .orElse(null));

        if (clientePropio == null
                || venta.getCliente() == null
                || !clientePropio.getIdCliente().equals(venta.getCliente().getIdCliente())) {
            throw new AccessDeniedException("La venta no pertenece al cliente autenticado");
        }
    }

    private String resolverUrlBaseBackUrls() {
        String url = backUrl;
        if (!StringUtils.hasText(url)) {
            url = publicUrl;
        }
        if (!StringUtils.hasText(url)) {
            url = frontendBaseUrl;
        }
        return quitarBarraFinal(url);
    }

    private String quitarBarraFinal(String url) {
        if (!StringUtils.hasText(url)) {
            throw new MercadoPagoIntegrationException(
                    "Mercado Pago no está configurado: falta MP_BACK_URL o FRONTEND_BASE_URL");
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
