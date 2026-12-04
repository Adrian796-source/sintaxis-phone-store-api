package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.DetalleVentaRequestDTO;
import com.adrian.sintaxis.dto.DetalleVentaResponseDTO;
import com.adrian.sintaxis.dto.ReporteVentaDTO;
import com.adrian.sintaxis.dto.VentaRequestDTO;
import com.adrian.sintaxis.dto.VentaResponseDTO;
import com.adrian.sintaxis.exception.ResourceNotFoundException;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.DetalleVenta;
import com.adrian.sintaxis.model.Producto;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ProductoRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adrian.sintaxis.exception.*;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class VentaService implements IVentaService {

    // 🔥 Constante para el estado "Pagada", "cancelada" y "venta no encontrada por id"
    private static final String ESTADO_PAGADA = "Pagada";
    private static final String ESTADO_CANCELADA = "Cancelada";
    private static final String ESTADO_RECHAZADA = "Rechazada";
    private static final String ESTADO_REEMBOLSADA = "Reembolsada";
    private static final String ESTADO_CONTRACARGO = "Contracargo";
    // 🔥 Constante para el mensaje de error de recurso no encontrado
    private static final String VENTA_NO_ENCONTRADA = "Venta no encontrada con id: ";
    private static final int PUNTOS_POR_VENTA = 10;
    private static final List<String> ESTADOS_VALIDOS = List.of(
            "Pendiente", ESTADO_PAGADA, "Entregada", ESTADO_RECHAZADA,
            ESTADO_REEMBOLSADA, ESTADO_CONTRACARGO, ESTADO_CANCELADA);
    private static final Set<String> ESTADOS_QUE_LIBERAN_STOCK = Set.of(
            ESTADO_CANCELADA, ESTADO_RECHAZADA, ESTADO_REEMBOLSADA, ESTADO_CONTRACARGO);
    private static final double DESCUENTO_VIP = 0.10;

    private final VentaRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final ProductoRepository productoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ClienteService clienteService;

    private DetalleVentaResponseDTO toDetalleDTO(DetalleVenta detalle) {
        if (detalle == null) {
            return null;
        }
        DetalleVentaResponseDTO dto = new DetalleVentaResponseDTO();
        dto.setIdDetalleVenta(detalle.getIdDetalleVenta());
        if (detalle.getProducto() != null) {
            dto.setIdProducto(detalle.getProducto().getIdProducto());
            dto.setNombreProducto(detalle.getProducto().getNombre());
        }
        dto.setCantidad(detalle.getCantidad());
        dto.setPrecioUnitario(detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : 0.0);
        double cantidad = detalle.getCantidad();
        double precioUnitario = detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : 0.0;
        dto.setSubtotalDetalle(precioUnitario * cantidad);
        return dto;
    }

    private VentaResponseDTO toDTO(Venta venta) {
        if (venta == null) {
            return null;
        }
        VentaResponseDTO dto = new VentaResponseDTO();
        dto.setIdVenta(venta.getIdVenta());
        dto.setFecha(venta.getFecha());
        dto.setEstado(venta.getEstado() != null ? venta.getEstado() : "Pendiente");
        dto.setMetodoPago(venta.getMetodoPago() != null ? venta.getMetodoPago() : "EFECTIVO");
        dto.setSubtotal(venta.getSubtotal() != null ? venta.getSubtotal() : 0.0);
        dto.setDescuento(venta.getDescuento() != null ? venta.getDescuento() : 0.0);
        dto.setTotal(venta.getTotal() != null ? venta.getTotal() : 0.0);
        dto.setMpPreferenceId(venta.getMpPreferenceId());
        dto.setMpStatus(venta.getMpStatus());
        dto.setMpStatusDetail(venta.getMpStatusDetail());
        if (venta.getCliente() != null) {
            dto.setIdCliente(venta.getCliente().getIdCliente());
            dto.setNombreCliente(venta.getCliente().getNombre() != null ? venta.getCliente().getNombre() : "");
            dto.setApellidoCliente(venta.getCliente().getApellido() != null ? venta.getCliente().getApellido() : "");
        }
        if (venta.getDetalles() != null) {
            dto.setDetalles(venta.getDetalles().stream()
                    .filter(d -> d != null)
                    .map(this::toDetalleDTO)
                    .filter(d -> d != null)
                    .toList());
        } else {
            dto.setDetalles(List.of());
        }
        return dto;
    }

    /**
     * Indica si la petición actual fue realizada por un usuario con rol CLIENTE.
     * En ese caso la venta SIEMPRE debe quedar asociada a su propio perfil.
     */
    private boolean esClienteAutenticado() {
        return tieneRol("ROLE_CLIENTE");
    }

    /**
     * Indica si la petición actual corresponde a un usuario de backoffice.
     * ADMIN y EMPLEADO pueden registrar ventas para un cliente existente.
     */
    private boolean esStaffAutenticado() {
        return tieneRol("ROLE_ADMIN") || tieneRol("ROLE_EMPLEADO");
    }

    private boolean tieneRol(String rol) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null
                && auth.isAuthenticated()
                && !"anonymousUser".equals(auth.getPrincipal())
                && auth.getAuthorities().stream()
                        .anyMatch(a -> rol.equals(a.getAuthority()));
    }

    /**
     * Resuelve el cliente activo del usuario autenticado, primero por la relación
     * Usuario -> Cliente y luego por email como respaldo (datos históricos).
     */
    private Cliente resolverClientePropio() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        return usuarioRepository.findByEmail(email)
                .map(Usuario::getCliente)
                .filter(c -> c != null && c.isActivo())
                .orElseGet(() -> clienteRepository.findFirstByEmail(email)
                        .filter(Cliente::isActivo)
                        .orElse(null));
    }

    @Override
    public VentaResponseDTO guardar(VentaRequestDTO dto) {
        if (!ESTADOS_VALIDOS.contains(dto.getEstado())) {
            throw new EstadoInvalidoException("Estado inválido. Los estados válidos son: " + ESTADOS_VALIDOS);
        }
        if (dto.getDetalles() == null || dto.getDetalles().isEmpty()) {
            throw new VentaSinDetallesException("La venta debe tener al menos un producto");
        }

        Cliente cliente;

        if (esClienteAutenticado()) {
            // La compra de un CLIENTE siempre se vincula a su propio perfil.
            // El idCliente enviado por el navegador se ignora por seguridad.
            cliente = resolverClientePropio();
            if (cliente == null) {
                throw new UsuarioSinClienteException(
                        "El usuario autenticado no tiene un cliente activo asociado");
            }
        } else if (esStaffAutenticado()) {
            // Backoffice: ADMIN/EMPLEADO deben indicar un cliente existente y activo.
            if (dto.getIdCliente() == null) {
                throw new UsuarioSinClienteException(
                        "Debe indicar un idCliente activo para registrar la venta");
            }
            cliente = clienteRepository.findById(dto.getIdCliente())
                    .filter(Cliente::isActivo)
                    .orElseThrow(() -> new ClienteNoEncontradoException(
                            "Cliente no encontrado o inactivo con id: " + dto.getIdCliente()));
        } else {
            // Defensa en profundidad: la compra desde la tienda exige ROLE_CLIENTE.
            throw new UsuarioSinClienteException(
                    "La compra en la tienda requiere iniciar sesión con una cuenta de cliente");
        }

        Venta venta = new Venta();
        venta.setCliente(cliente);
        venta.setEstado(dto.getEstado());
        String metodoPago = dto.getMetodoPago() != null
                ? dto.getMetodoPago().trim().toUpperCase(Locale.ROOT)
                : "EFECTIVO";
        // Cualquier alias de QR (QR, PAGO_QR, BILLETERA_QR, etc.) se persiste
        // bajo el identificador canónico para que aparezca correctamente tanto
        // en el panel de Ventas como en el historial del cliente.
        if (metodoPago.contains("QR")) {
            metodoPago = "MERCADO_PAGO_QR";
        }
        venta.setMetodoPago(metodoPago);
        venta.setFecha(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        venta.setActivo(true);

        // ✅ VALIDAR STOCK ANTES DE PROCESAR LA VENTA
        for (DetalleVentaRequestDTO d : dto.getDetalles()) {
            Producto producto = productoRepository.findById(d.getIdProducto())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con id: " + d.getIdProducto()));
            
            if (producto.getStock() < d.getCantidad()) {
                throw new StockInsuficienteException(
                    String.format("Stock insuficiente para '%s'. Disponible: %d, Solicitado: %d",
                        producto.getNombre(), producto.getStock(), d.getCantidad())
                );
            }
        }

        List<DetalleVenta> detalles = dto.getDetalles().stream().map(d -> {
            Producto producto = productoRepository.findById(d.getIdProducto())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con id: " + d.getIdProducto()));
            producto.reducirStock(d.getCantidad());
            DetalleVenta detalle = new DetalleVenta();
            detalle.setProducto(producto);
            detalle.setCantidad(d.getCantidad());
            detalle.setPrecioUnitario(producto.getPrecio());
            detalle.setVenta(venta);
            return detalle;
        }).toList();

        double subtotal = detalles.stream()
                .mapToDouble(d -> d.getPrecioUnitario() * d.getCantidad())
                .sum();
        double descuento = dto.getDescuento() != null ? dto.getDescuento() : 0.0;
        if (cliente.isEsVip()) {
            descuento += subtotal * DESCUENTO_VIP;
        }

        venta.setDetalles(detalles);
        venta.setSubtotal(subtotal);
        venta.setDescuento(descuento);
        venta.setTotal(subtotal - descuento);

        if (ESTADO_PAGADA.equals(dto.getEstado())) {
            int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
            clienteService.agregarPuntos(cliente.getIdCliente(), puntos);
            venta.setPuntosOtorgados(true);
        }

        Venta ventaGuardada = ventaRepository.save(venta);
        return toDTO(ventaGuardada);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VentaResponseDTO> buscarPorId(Long id) {
        return Optional.of(ventaRepository.findById(id)
                .map(this::toDTO)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + id)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<VentaResponseDTO> listarTodos() {
        List<Venta> ventas = ventaRepository.findAllWithDetalles();
        for (Venta venta : ventas) {
            org.hibernate.Hibernate.initialize(venta.getDetalles());
            if (venta.getDetalles() != null) {
                for (DetalleVenta detalle : venta.getDetalles()) {
                    if (detalle != null) {
                        org.hibernate.Hibernate.initialize(detalle.getProducto());
                    }
                }
            }
            if (venta.getCliente() != null) {
                org.hibernate.Hibernate.initialize(venta.getCliente());
            }
        }
        return ventas.stream()
                .filter(v -> v != null)
                .map(this::toDTO)
                .filter(d -> d != null)
                .toList();
    }

    @Override
    public VentaResponseDTO actualizar(Long id, VentaRequestDTO dto) {
        Venta existente = ventaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + id));

        if (ESTADO_CANCELADA.equals(existente.getEstado())) {
            throw new VentaCanceladaException("No se puede modificar una venta cancelada");
        }

        existente.setMetodoPago(dto.getMetodoPago());
        double descuento = dto.getDescuento() != null ? dto.getDescuento() : 0.0;
        existente.setDescuento(descuento);
        existente.setTotal(existente.getSubtotal() - descuento);
        return toDTO(ventaRepository.save(existente));
    }


    @Override
    public void eliminar(Long id) {
        Venta venta = ventaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + id));
        venta.setActivo(false);
        ventaRepository.save(venta);
    }


    @Override
    @Transactional(readOnly = true)
    public List<VentaResponseDTO> misVentas(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        Cliente cliente = usuario.getCliente();
        if (cliente == null || !cliente.isActivo()) {
            cliente = clienteRepository.findFirstByEmail(email)
                    .filter(Cliente::isActivo)
                    .orElse(null);
        }
        if (cliente == null) {
            throw new UsuarioSinClienteException("El usuario no tiene un cliente asociado");
        }
        return ventaRepository.findByClienteIdCliente(cliente.getIdCliente())
                .stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Double totalRecaudado(LocalDateTime desde, LocalDateTime hasta) {
        if (desde.isAfter(hasta)) throw new FechasInvalidasException("La fecha 'desde' no puede ser posterior a 'hasta'");
        return ventaRepository.totalRecaudadoEntreFechas(desde, hasta);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> ventasPorEstado() {
        Map<String, Long> resultado = new LinkedHashMap<>();
        ventaRepository.contarPorEstado().forEach(row -> resultado.put((String) row[0], (Long) row[1]));
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReporteVentaDTO> topClientes() {
        return ventaRepository.topClientes().stream()
                .map(row -> new ReporteVentaDTO(
                        row[1] + " " + row[2],
                        Map.of("cantidadVentas", row[3], "totalGastado", row[4])
                )).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<VentaResponseDTO> buscarPorCliente(Long idCliente) {
        return ventaRepository.findByClienteIdCliente(idCliente).stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<VentaResponseDTO> buscarPorEstado(String estado) {
        if (!ESTADOS_VALIDOS.contains(estado)) {
            throw new EstadoInvalidoException("Estado inválido. Los estados válidos son: " + ESTADOS_VALIDOS);
        }
        return ventaRepository.findByEstado(estado).stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<VentaResponseDTO> buscarPorRangoFechas(LocalDateTime desde, LocalDateTime hasta) {
        if (desde.isAfter(hasta)) {
            throw new FechasInvalidasException("La fecha 'desde' no puede ser posterior a 'hasta'");
        }
        return ventaRepository.findByFechaBetween(desde, hasta).stream().map(this::toDTO).toList();
    }

    @Override
    public VentaResponseDTO cambiarEstado(Long id, String nuevoEstado) {
        if (!ESTADOS_VALIDOS.contains(nuevoEstado)) {
            throw new EstadoInvalidoException("Estado inválido. Los estados válidos son: " + ESTADOS_VALIDOS);
        }
        Venta venta = ventaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + id));

        if (esEstadoTerminal(venta.getEstado())) {
            throw new VentaCanceladaException(
                    "No se puede cambiar el estado de una venta cancelada, rechazada, reembolsada o con contracargo");
        }

        // Los pagos online de Mercado Pago solo se confirman por webhook firmado.
        if (ESTADO_PAGADA.equals(nuevoEstado) && esMetodoMercadoPagoOnline(venta.getMetodoPago())) {
            throw new EstadoInvalidoException(
                    "Las ventas de Mercado Pago solo pueden marcarse Pagadas mediante el webhook firmado");
        }

        aplicarTransicionEstado(venta, nuevoEstado);
        return toDTO(ventaRepository.save(venta));
    }

    /**
     * Aplica el resultado confirmado por Mercado Pago. El estado y el monto se
     * resuelven server-side; nunca se confía en datos enviados por el navegador.
     */
    @Override
    public VentaResponseDTO aplicarResultadoPago(Long idVenta, Long paymentId,
                                                 String mpStatus, String mpStatusDetail,
                                                 BigDecimal montoConfirmado) {
        Venta venta = ventaRepository.findById(idVenta)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + idVenta));

        // Evita que un pago distinto modifique una venta ya vinculada.
        if (venta.getMpPaymentId() != null && !venta.getMpPaymentId().equals(paymentId)) {
            throw new EstadoInvalidoException(
                    "La venta ya está vinculada a otro pago de Mercado Pago");
        }

        venta.setMpPaymentId(paymentId);
        venta.setMpStatus(mpStatus);
        venta.setMpStatusDetail(mpStatusDetail);

        String nuevoEstado = mapearEstadoMercadoPago(mpStatus);
        if (nuevoEstado == null) {
            return toDTO(ventaRepository.save(venta));
        }

        if (ESTADO_PAGADA.equals(nuevoEstado)) {
            if (montoConfirmado == null || venta.getTotal() == null
                    || montoConfirmado.subtract(BigDecimal.valueOf(venta.getTotal())).abs()
                    .compareTo(new BigDecimal("0.01")) > 0) {
                throw new PagoMontoInvalidoException(
                        "El monto confirmado por Mercado Pago no coincide con el total de la venta");
            }
            if (esEstadoTerminal(venta.getEstado())) {
                // Un pago aprobado no debe revivir ventas rechazadas, reembolsadas o canceladas.
                return toDTO(ventaRepository.save(venta));
            }
        }

        // Los webhooks pueden llegar duplicados o fuera de orden. Nunca se
        // degrada una venta ya pagada/entregada por un "pending" tardío.
        String estadoActual = venta.getEstado();
        if (esEstadoTerminal(estadoActual) && !esEstadoTerminal(nuevoEstado)) {
            return toDTO(ventaRepository.save(venta));
        }
        if (("Pagada".equals(estadoActual) || "Entregada".equals(estadoActual))
                && "Pendiente".equals(nuevoEstado)) {
            return toDTO(ventaRepository.save(venta));
        }
        if ("Entregada".equals(estadoActual) && ESTADO_PAGADA.equals(nuevoEstado)) {
            return toDTO(ventaRepository.save(venta));
        }

        aplicarTransicionEstado(venta, nuevoEstado);
        return toDTO(ventaRepository.save(venta));
    }

    private void aplicarTransicionEstado(Venta venta, String nuevoEstado) {
        String estadoAnterior = venta.getEstado();
        if (nuevoEstado.equals(estadoAnterior)) {
            return;
        }

        venta.setEstado(nuevoEstado);

        if (ESTADOS_QUE_LIBERAN_STOCK.contains(nuevoEstado) && !venta.isStockRestaurado()) {
            venta.getDetalles().forEach(d -> {
                d.getProducto().devolverStock(d.getCantidad());
                productoRepository.save(d.getProducto());
            });
            venta.setStockRestaurado(true);
        }

        if (ESTADO_PAGADA.equals(nuevoEstado) && !venta.isPuntosOtorgados()) {
            int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
            clienteService.agregarPuntos(venta.getCliente().getIdCliente(), puntos);
            venta.setPuntosOtorgados(true);
        }

        // Compatibilidad con ventas históricas: si el estado anterior era pagado,
        // los puntos se consideran vigentes aunque el flag no existiera antes.
        boolean puntosVigentes = venta.isPuntosOtorgados()
                || ESTADO_PAGADA.equals(estadoAnterior)
                || "Entregada".equals(estadoAnterior);
        if (ESTADOS_QUE_LIBERAN_STOCK.contains(nuevoEstado) && puntosVigentes) {
            int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
            clienteService.restarPuntos(venta.getCliente().getIdCliente(), puntos);
            venta.setPuntosOtorgados(false);
        }
    }

    private boolean esEstadoTerminal(String estado) {
        return ESTADO_CANCELADA.equals(estado)
                || ESTADO_RECHAZADA.equals(estado)
                || ESTADO_REEMBOLSADA.equals(estado)
                || ESTADO_CONTRACARGO.equals(estado);
    }

    private boolean esMetodoMercadoPagoOnline(String metodoPago) {
        if (metodoPago == null) {
            return false;
        }
        String metodo = metodoPago.trim().toUpperCase(Locale.ROOT);
        return "MERCADO_PAGO_CREDITO".equals(metodo)
                || "MERCADO_PAGO_DEBITO".equals(metodo)
                || "MERCADO_PAGO_QR".equals(metodo);
    }

    private String mapearEstadoMercadoPago(String mpStatus) {
        if (mpStatus == null) {
            return null;
        }
        return switch (mpStatus.trim().toLowerCase(Locale.ROOT)) {
            case "approved", "processed" -> ESTADO_PAGADA;
            case "pending", "in_process", "processing", "authorized", "action_required" -> "Pendiente";
            case "rejected", "failed" -> ESTADO_RECHAZADA;
            case "cancelled", "canceled" -> ESTADO_CANCELADA;
            case "refunded" -> ESTADO_REEMBOLSADA;
            case "charged_back" -> ESTADO_CONTRACARGO;
            default -> null;
        };
    }
}
