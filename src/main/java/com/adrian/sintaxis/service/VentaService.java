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
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class VentaService implements IVentaService {

    // 🔥 Constante para el estado "Pagada", "cancelada" y "venta no encontrada por id"
    private static final String ESTADO_PAGADA = "Pagada";
    private static final String ESTADO_CANCELADA = "Cancelada";
    // 🔥 Constante para el mensaje de error de recurso no encontrado
    private static final String VENTA_NO_ENCONTRADA = "Venta no encontrada con id: ";
    private static final int PUNTOS_POR_VENTA = 10;
    private static final List<String> ESTADOS_VALIDOS = List.of("Pendiente", ESTADO_PAGADA, "Entregada", ESTADO_CANCELADA);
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
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null
                && auth.isAuthenticated()
                && !"anonymousUser".equals(auth.getPrincipal())
                && auth.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));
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

        boolean esClienteAutenticado = esClienteAutenticado();
        Cliente cliente = esClienteAutenticado ? resolverClientePropio() : null;

        // Solo se acepta el idCliente del payload cuando quien compra no es un
        // CLIENTE autenticado (invitado, o ADMIN/EMPLEADO vendiendo a un tercero)
        // y siempre que el cliente esté activo.
        if (cliente == null && !esClienteAutenticado && dto.getIdCliente() != null) {
            cliente = clienteRepository.findById(dto.getIdCliente())
                    .filter(Cliente::isActivo)
                    .orElse(null);
        }

        if (cliente == null) {
            if (esClienteAutenticado) {
                throw new UsuarioSinClienteException(
                        "El usuario autenticado no tiene un cliente activo asociado");
            }
            Cliente nuevo = new Cliente();
            nuevo.setNombre("Cliente");
            nuevo.setApellido("Invitado");
            nuevo.setEmail("invitado_" + System.currentTimeMillis() + "@sintaxis.com");
            nuevo.setTelefono("000000000");
            nuevo.setActivo(true);
            cliente = clienteRepository.save(nuevo);
        }

        Venta venta = new Venta();
        venta.setCliente(cliente);
        venta.setEstado(dto.getEstado());
        venta.setMetodoPago(dto.getMetodoPago());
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

        Venta ventaGuardada = ventaRepository.save(venta);

        if (ESTADO_PAGADA.equals(dto.getEstado())) {
            int puntos = clienteService.calcularPuntosPorMonto(ventaGuardada.getTotal());
            clienteService.agregarPuntos(cliente.getIdCliente(), puntos);
        }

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

        if (ESTADO_CANCELADA.equals(venta.getEstado())) {
            throw new VentaCanceladaException("No se puede cambiar el estado de una venta cancelada");
        }

        String estadoAnterior = venta.getEstado();
        venta.setEstado(nuevoEstado);

        if (ESTADO_CANCELADA.equals(nuevoEstado)) {
            venta.getDetalles().forEach(d -> {
                d.getProducto().devolverStock(d.getCantidad());
                productoRepository.save(d.getProducto());
            });
            if (ESTADO_PAGADA.equals(estadoAnterior)) {
                int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
                clienteService.restarPuntos(venta.getCliente().getIdCliente(), puntos);
            }
        }

        if (ESTADO_PAGADA.equals(nuevoEstado) && !ESTADO_PAGADA.equals(estadoAnterior)) {
            int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
            clienteService.agregarPuntos(venta.getCliente().getIdCliente(), puntos);
        }

        return toDTO(ventaRepository.save(venta));
    }
}
