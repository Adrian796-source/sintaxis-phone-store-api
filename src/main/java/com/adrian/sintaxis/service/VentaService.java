package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.DetalleVentaRequestDTO;
import com.adrian.sintaxis.dto.DetalleVentaResponseDTO;
import com.adrian.sintaxis.dto.ReporteVentaDTO;
import com.adrian.sintaxis.dto.VentaCreacionResult;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adrian.sintaxis.exception.*;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class VentaService implements IVentaService {

    // 🔥 Constante para el estado "Pagada", "cancelada" y "venta no encontrada por id"
    private static final String ESTADO_PENDIENTE = "Pendiente";
    private static final String ESTADO_ENTREGADA = "Entregada";
    private static final String ESTADO_PAGADA = "Pagada";
    private static final String ESTADO_CANCELADA = "Cancelada";
    private static final String ESTADO_RECHAZADA = "Rechazada";
    private static final String ESTADO_REEMBOLSADA = "Reembolsada";
    private static final String ESTADO_CONTRACARGO = "Contracargo";
    // 🔥 Constante para el mensaje de error de recurso no encontrado
    private static final String VENTA_NO_ENCONTRADA = "Venta no encontrada con id: ";
    private static final String PRODUCTO_NO_ENCONTRADO = "Producto no encontrado con id: ";
    private static final String METODO_EFECTIVO = "EFECTIVO";
    private static final String METODO_MERCADO_PAGO_QR = "MERCADO_PAGO_QR";
    private static final int PUNTOS_POR_VENTA = 10;
    private static final List<String> ESTADOS_VALIDOS = List.of(
            ESTADO_PENDIENTE, ESTADO_PAGADA, ESTADO_ENTREGADA, ESTADO_RECHAZADA,
            ESTADO_REEMBOLSADA, ESTADO_CONTRACARGO, ESTADO_CANCELADA);
    private static final Set<String> ESTADOS_QUE_LIBERAN_STOCK = Set.of(
            ESTADO_CANCELADA, ESTADO_RECHAZADA, ESTADO_REEMBOLSADA, ESTADO_CONTRACARGO);
    // Una venta Pagada o Entregada ya está confirmada: ambos estados deben
    // otorgar puntos (el flag puntosOtorgados evita duplicados al pasar de
    // Pagada a Entregada).
    private static final Set<String> ESTADOS_QUE_OTORGAN_PUNTOS = Set.of(
            ESTADO_PAGADA, ESTADO_ENTREGADA);
    private static final Set<String> METODOS_PAGO_VALIDOS = Set.of(
            METODO_EFECTIVO,
            "TARJETA",
            "TARJETA_CREDITO",
            "TARJETA_DEBITO",
            "TRANSFERENCIA",
            "MERCADO_PAGO_CREDITO",
            "MERCADO_PAGO_DEBITO",
            "MERCADO_PAGO_TRANSFERENCIA",
            METODO_MERCADO_PAGO_QR);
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
            dto.setProductoNombre(detalle.getProducto().getNombre());
        }
        dto.setCantidad(detalle.getCantidad());
        double cantidad = detalle.getCantidad();
        double precioUnitario = detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : 0.0;
        double subtotalDetalle = detalle.getSubtotal() != null
                ? detalle.getSubtotal()
                : precioUnitario * cantidad;
        dto.setPrecioUnitario(precioUnitario);
        dto.setSubtotalDetalle(subtotalDetalle);
        dto.setSubtotal(subtotalDetalle);
        return dto;
    }

    private VentaResponseDTO toDTO(Venta venta) {
        if (venta == null) {
            return null;
        }
        VentaResponseDTO dto = new VentaResponseDTO();
        dto.setIdVenta(venta.getIdVenta());
        dto.setFecha(venta.getFecha());
        dto.setEstado(venta.getEstado() != null ? venta.getEstado() : ESTADO_PENDIENTE);
        dto.setMetodoPago(venta.getMetodoPago() != null ? venta.getMetodoPago() : METODO_EFECTIVO);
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
            dto.setEmailCliente(venta.getCliente().getEmail());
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
        return guardarConIdempotencia(dto, null).venta();
    }

    /**
     * Crea una venta de forma idempotente. Si {@code idempotencyKey} ya fue
     * procesada, devuelve la venta existente ({@code replay=true}) sin crear
     * una segunda ni decrementar stock de nuevo. Una carrera concurrente sobre
     * la misma clave se resuelve con la restricción única de base de datos y se
     * responde 409 (la transacción que pierde revierte también su decremento de
     * stock).
     */
    @Override
    public VentaCreacionResult guardarConIdempotencia(VentaRequestDTO dto, String idempotencyKey) {
        String clave = normalizarClaveIdempotencia(idempotencyKey);

        if (clave != null) {
            Optional<Venta> existente = ventaRepository.findByIdempotencyKey(clave);
            if (existente.isPresent()) {
                log.info("Reintento de checkout con clave de idempotencia ya procesada: {}", clave);
                return new VentaCreacionResult(toDTO(existente.get()), true);
            }
        }

        VentaResponseDTO creada = crearVenta(dto, clave);
        return new VentaCreacionResult(creada, false);
    }

    private String normalizarClaveIdempotencia(String idempotencyKey) {
        if (idempotencyKey == null) {
            return null;
        }
        String clave = idempotencyKey.trim();
        return clave.isEmpty() ? null : clave;
    }

    private VentaResponseDTO crearVenta(VentaRequestDTO dto, String clave) {
        boolean esCliente = esClienteAutenticado();

        // Un CLIENTE nunca puede elegir el estado: la tienda siempre crea la venta
        // como Pendiente y el pago se confirma server-side (webhook o backoffice).
        if (!esCliente && !ESTADOS_VALIDOS.contains(dto.getEstado())) {
            throw new EstadoInvalidoException("Estado inválido. Los estados válidos son: " + ESTADOS_VALIDOS);
        }
        if (dto.getDetalles() == null || dto.getDetalles().isEmpty()) {
            throw new VentaSinDetallesException("La venta debe tener al menos un producto");
        }

        Cliente cliente;

        if (esCliente) {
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

        if (dto.getDescuento() != null && !Double.isFinite(dto.getDescuento())) {
            throw new ValoresInvalidosException("El descuento debe ser un número válido");
        }

        Venta venta = new Venta();
        venta.setCliente(cliente);
        String estadoInicial = esCliente ? ESTADO_PENDIENTE : dto.getEstado();
        venta.setEstado(estadoInicial);
        venta.setMetodoPago(normalizarMetodoPago(dto.getMetodoPago()));
        venta.setFecha(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        venta.setActivo(true);

        // Consolidar líneas duplicadas: dos renglones del mismo producto no deben
        // poder saltarse la validación de stock por separado.
        Map<Long, Integer> cantidadesPorProducto = consolidarCantidades(dto.getDetalles());

        // Bloqueo pesimista en orden consistente (por id) para serializar los
        // checkouts concurrentes sobre la misma unidad y evitar deadlocks. Con
        // la fila bloqueada, una segunda compra de la última unidad espera a que
        // la primera confirme y luego detecta el stock agotado.
        List<Long> idsOrdenados = cantidadesPorProducto.keySet().stream().sorted().toList();
        for (Long idProducto : idsOrdenados) {
            productoRepository.findByIdForUpdate(idProducto)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            PRODUCTO_NO_ENCONTRADO + idProducto));
        }

        // Decremento atómico por producto: la condición stock >= cantidad se
        // evalúa en la base de datos, evitando sobreventa bajo concurrencia.
        for (Map.Entry<Long, Integer> entry : cantidadesPorProducto.entrySet()) {
            int actualizados = productoRepository.reducirStockAtomico(entry.getKey(), entry.getValue());
            if (actualizados == 0) {
                Producto producto = productoRepository.findById(entry.getKey())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                PRODUCTO_NO_ENCONTRADO + entry.getKey()));
                throw new StockInsuficienteException(
                        String.format("Stock insuficiente para '%s'. Disponible: %d, Solicitado: %d",
                                producto.getNombre(), producto.getStock(), entry.getValue()));
            }
        }

        List<DetalleVenta> detalles = cantidadesPorProducto.entrySet().stream().map(entry -> {
            Producto producto = productoRepository.findById(entry.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            PRODUCTO_NO_ENCONTRADO + entry.getKey()));
            DetalleVenta detalle = new DetalleVenta();
            detalle.setProducto(producto);
            detalle.setCantidad(entry.getValue());
            detalle.setPrecioUnitario(producto.getPrecio());
            detalle.setSubtotal((producto.getPrecio() != null ? producto.getPrecio() : 0.0) * entry.getValue());
            detalle.setVenta(venta);
            return detalle;
        }).toList();

        double subtotal = detalles.stream()
                .mapToDouble(d -> (d.getPrecioUnitario() != null ? d.getPrecioUnitario() : 0.0) * d.getCantidad())
                .sum();

        // El descuento nunca se toma del navegador para una compra de tienda.
        // Para CLIENTE solo aplica el beneficio VIP calculado con su perfil real.
        double descuento;
        if (esCliente) {
            descuento = cliente.isEsVip() ? subtotal * DESCUENTO_VIP : 0.0;
        } else {
            descuento = dto.getDescuento() != null ? dto.getDescuento() : 0.0;
            if (cliente.isEsVip()) {
                descuento += subtotal * DESCUENTO_VIP;
            }
            descuento = Math.max(0.0, Math.min(descuento, subtotal));
        }

        venta.setDetalles(new ArrayList<>(detalles));
        venta.setSubtotal(subtotal);
        venta.setDescuento(descuento);
        venta.setTotal(subtotal - descuento);

        // La clave de idempotencia queda ligada a la venta. Su restricción única
        // es la que impide que un checkout concurrente duplique la venta.
        if (clave != null) {
            venta.setIdempotencyKey(clave);
        }

        if (ESTADOS_QUE_OTORGAN_PUNTOS.contains(estadoInicial)) {
            int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
            if (puntos > 0) {
                clienteService.agregarPuntos(cliente.getIdCliente(), puntos);
                log.info("Venta en estado {}: {} puntos otorgados al cliente {}",
                        estadoInicial, puntos, cliente.getIdCliente());
            }
            venta.setPuntosOtorgados(true);
        }

        Venta ventaGuardada;
        if (clave != null) {
            // saveAndFlush fuerza la ejecución del INSERT dentro de la transacción,
            // de modo que una violación de la clave única de idempotencia (carrera
            // concurrente) se detecta aquí y revierte también el decremento de stock.
            try {
                ventaGuardada = ventaRepository.saveAndFlush(venta);
            } catch (DataIntegrityViolationException ex) {
                log.info("Checkout concurrente con clave de idempotencia duplicada: {}", clave);
                throw new VentaIdempotenciaConflictException(
                        "Ya existe una venta registrada para esta clave de idempotencia");
            }
        } else {
            ventaGuardada = ventaRepository.save(venta);
        }
        return toDTO(ventaGuardada);
    }

    /**
     * Valida y normaliza el método de pago en la capa de servicio (zero-trust:
     * no se confía en la lista del frontend ni en la documentación Swagger).
     */
    private String normalizarMetodoPago(String metodoPago) {
        String metodo = metodoPago != null
                ? metodoPago.trim().toUpperCase(Locale.ROOT)
                : METODO_EFECTIVO;
        // Cualquier alias de QR (QR, PAGO_QR, BILLETERA_QR, etc.) se persiste
        // bajo el identificador canónico para que aparezca correctamente tanto
        // en el panel de Ventas como en el historial del cliente.
        if (metodo.contains("QR")) {
            return METODO_MERCADO_PAGO_QR;
        }
        if (!METODOS_PAGO_VALIDOS.contains(metodo)) {
            throw new ValoresInvalidosException(
                    "Método de pago inválido. Valores permitidos: " + METODOS_PAGO_VALIDOS);
        }
        return metodo;
    }

    private Map<Long, Integer> consolidarCantidades(List<DetalleVentaRequestDTO> lineas) {
        // Se acumula en long para evitar desbordes de int (p. ej. dos líneas con
        // cantidades enormes del mismo producto). Un total negativo por overflow
        // evadiría la condición stock >= cantidad y aumentaría el stock.
        Map<Long, Long> acumuladas = new LinkedHashMap<>();
        for (DetalleVentaRequestDTO linea : lineas) {
            if (linea == null || linea.getIdProducto() == null) {
                throw new ResourceNotFoundException("Producto no encontrado en el detalle de la venta");
            }
            if (linea.getCantidad() <= 0) {
                throw new CantidadInvalidaException("La cantidad debe ser mayor a 0");
            }
            long total = acumuladas.getOrDefault(linea.getIdProducto(), 0L) + linea.getCantidad();
            if (total > Integer.MAX_VALUE) {
                throw new CantidadInvalidaException("La cantidad total por producto es demasiado grande");
            }
            acumuladas.put(linea.getIdProducto(), total);
        }
        Map<Long, Integer> cantidades = new LinkedHashMap<>();
        acumuladas.forEach((idProducto, cantidad) -> cantidades.put(idProducto, cantidad.intValue()));
        return cantidades;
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

        // Una venta pagada, entregada, rechazada, reembolsada o en contracargo
        // ya tiene un cobro y un historial contable: no se puede reescribir su
        // método de pago, descuento ni total desde el backoffice.
        if (!ESTADO_PENDIENTE.equals(existente.getEstado())) {
            throw new EstadoInvalidoException(
                    "Solo se pueden modificar ventas Pendientes. Estado actual: " + existente.getEstado());
        }

        existente.setMetodoPago(normalizarMetodoPago(dto.getMetodoPago()));
        double descuento = dto.getDescuento() != null ? dto.getDescuento() : 0.0;
        if (!Double.isFinite(descuento)) {
            throw new ValoresInvalidosException("El descuento debe ser un número válido");
        }
        double subtotal = existente.getSubtotal() != null ? existente.getSubtotal() : 0.0;
        // El descuento de backoffice se acota para no generar totales negativos.
        descuento = Math.max(0.0, Math.min(descuento, subtotal));
        existente.setDescuento(descuento);
        existente.setTotal(subtotal - descuento);
        return toDTO(ventaRepository.save(existente));
    }

    /**
     * Cancela ventas Pendientes que quedaron abandonadas y libera el stock
     * reservado al crearlas. Sin esto, un cliente podría bloquear todo el
     * inventario creando órdenes de pago que nunca completa.
     *
     * @return cantidad de ventas canceladas
     */
    @Transactional
    public int cancelarPendientesExpiradas(int minutos) {
        if (minutos <= 0) {
            return 0;
        }
        LocalDateTime limite = LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires"))
                .minusMinutes(minutos);
        List<Venta> pendientes = ventaRepository.findPendientesAnterioresA(limite);
        int canceladas = 0;
        for (Venta venta : pendientes) {
            try {
                cambiarEstado(venta.getIdVenta(), ESTADO_CANCELADA);
                canceladas++;
            } catch (RuntimeException ex) {
                log.warn("No se pudo cancelar la venta pendiente {}: {}",
                        venta.getIdVenta(), ex.getMessage());
            }
        }
        if (canceladas > 0) {
            log.info("🧹 Se cancelaron {} ventas Pendientes expiradas y se liberó su stock", canceladas);
        }
        return canceladas;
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
        // Bloqueo pesimista: serializa cambios de estado concurrentes sobre la
        // misma venta para que stock/puntos no se apliquen dos veces.
        Venta venta = ventaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + id));

        if (esEstadoTerminal(venta.getEstado())) {
            throw new VentaCanceladaException(
                    "No se puede cambiar el estado de una venta cancelada, rechazada, reembolsada o con contracargo");
        }

        // Los pagos online de Mercado Pago solo se confirman por webhook firmado.
        // "Entregada" también implica un cobro confirmado y otorga puntos, por lo
        // que tampoco puede fijarse manualmente para una venta online.
        if (ESTADOS_QUE_OTORGAN_PUNTOS.contains(nuevoEstado)
                && esMetodoMercadoPagoOnline(venta.getMetodoPago())) {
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
        // Bloqueo pesimista + verificación idempotente: un webhook duplicado o
        // concurrente espera a que termine el primero y luego no vuelve a sumar
        // puntos ni a mover stock.
        Venta venta = ventaRepository.findByIdForUpdate(idVenta)
                .orElseThrow(() -> new ResourceNotFoundException(VENTA_NO_ENCONTRADA + idVenta));

        // Defensa en profundidad: solo las ventas con checkout online de Mercado
        // Pago pueden ser modificadas por un resultado de pago. Una venta
        // EFECTIVO/TRANSFERENCIA se ignora sin tocar estado, stock, puntos ni
        // campos MP (el webhook se confirma con 200 para evitar reintentos).
        if (!esMetodoMercadoPagoOnline(venta.getMetodoPago())) {
            log.warn("Resultado de pago de Mercado Pago ignorado para la venta {}: "
                    + "metodoPago '{}' no corresponde a un checkout online",
                    idVenta, venta.getMetodoPago());
            return toDTO(venta);
        }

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
                // Si Mercado Pago cobró igual, debe reembolsarse manualmente: no se
                // descarta en silencio, se marca y se alerta en el log.
                venta.setMpStatusDetail("APPROVED_ON_TERMINAL_SALE_REFUND_REQUIRED");
                log.error("Pago {} aprobado para la venta {} en estado terminal '{}': "
                                + "requiere reembolso manual y revisión de stock",
                        paymentId, idVenta, venta.getEstado());
                return toDTO(ventaRepository.save(venta));
            }
        }

        // Los webhooks pueden llegar duplicados o fuera de orden. Nunca se
        // degrada una venta ya pagada/entregada por un "pending" tardío.
        String estadoActual = venta.getEstado();
        if (esEstadoTerminal(estadoActual) && !esEstadoTerminal(nuevoEstado)) {
            return toDTO(ventaRepository.save(venta));
        }
        if ((ESTADO_PAGADA.equals(estadoActual) || ESTADO_ENTREGADA.equals(estadoActual))
                && ESTADO_PENDIENTE.equals(nuevoEstado)) {
            return toDTO(ventaRepository.save(venta));
        }
        if (ESTADO_ENTREGADA.equals(estadoActual) && ESTADO_PAGADA.equals(nuevoEstado)) {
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

        // Ventas históricas huérfanas pueden no tener cliente. No se deben
        // otorgar ni restar puntos en ese caso, y nunca debe lanzarse un NPE.
        Cliente clienteVenta = venta.getCliente();

        if (ESTADOS_QUE_OTORGAN_PUNTOS.contains(nuevoEstado) && !venta.isPuntosOtorgados()) {
            if (clienteVenta == null) {
                log.warn("Venta {} sin cliente asociado: no se otorgan puntos.", venta.getIdVenta());
            } else {
                int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
                if (puntos > 0) {
                    clienteService.agregarPuntos(clienteVenta.getIdCliente(), puntos);
                    log.info("Venta {} en estado {}: {} puntos otorgados al cliente {}",
                            venta.getIdVenta(), nuevoEstado, puntos, clienteVenta.getIdCliente());
                }
                venta.setPuntosOtorgados(true);
            }
        }

        // Compatibilidad con ventas históricas: si el estado anterior era pagado,
        // los puntos se consideran vigentes aunque el flag no existiera antes.
        boolean puntosVigentes = venta.isPuntosOtorgados()
                || ESTADO_PAGADA.equals(estadoAnterior)
                || ESTADO_ENTREGADA.equals(estadoAnterior);
        if (ESTADOS_QUE_LIBERAN_STOCK.contains(nuevoEstado) && puntosVigentes) {
            if (clienteVenta == null) {
                log.warn("Venta {} sin cliente asociado: no se restan puntos.", venta.getIdVenta());
            } else {
                int puntos = clienteService.calcularPuntosPorMonto(venta.getTotal());
                if (puntos > 0) {
                    clienteService.restarPuntos(clienteVenta.getIdCliente(), puntos);
                }
            }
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
                || METODO_MERCADO_PAGO_QR.equals(metodo);
    }

    private String mapearEstadoMercadoPago(String mpStatus) {
        if (mpStatus == null) {
            return null;
        }
        return switch (mpStatus.trim().toLowerCase(Locale.ROOT)) {
            case "approved", "processed" -> ESTADO_PAGADA;
            case "pending", "in_process", "processing", "authorized", "action_required" -> ESTADO_PENDIENTE;
            case "rejected", "failed" -> ESTADO_RECHAZADA;
            case "cancelled", "canceled" -> ESTADO_CANCELADA;
            case "refunded" -> ESTADO_REEMBOLSADA;
            case "charged_back" -> ESTADO_CONTRACARGO;
            default -> null;
        };
    }
}
