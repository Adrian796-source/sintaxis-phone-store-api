package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.*;
import com.adrian.sintaxis.exception.ResourceNotFoundException;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.ConfiguracionPuntos;
import com.adrian.sintaxis.model.DetalleVenta;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ConfiguracionPuntosRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.adrian.sintaxis.exception.*;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ClienteService implements IClienteService {

    private static final long CONFIG_ID = 1L;
    private static final String CLIENTE_NO_ENCONTRADO = "Cliente no encontrado con id: ";

    private final ClienteRepository clienteRepository;
    private final ConfiguracionPuntosRepository configuracionPuntosRepository;
    private final VentaRepository ventaRepository;
    private final UsuarioRepository usuarioRepository;

    private ClienteResponseDTO toDTO(Cliente cliente) {
        ClienteResponseDTO dto = new ClienteResponseDTO();
        dto.setIdCliente(cliente.getIdCliente());
        dto.setNombre(cliente.getNombre());
        dto.setApellido(cliente.getApellido());
        dto.setEmail(cliente.getEmail());
        dto.setTelefono(cliente.getTelefono());
        dto.setDireccion(cliente.getDireccion());
        dto.setFechaRegistro(cliente.getFechaRegistro());
        dto.setEsVip(cliente.isEsVip());
        dto.setPuntosAcumulados(cliente.getPuntosAcumulados());
        dto.setActivo(cliente.isActivo());

        return dto;
    }

    private Cliente toEntity(ClienteRequestDTO dto, String emailNormalizado) {
        Cliente cliente = new Cliente();
        cliente.setNombre(dto.getNombre());
        cliente.setApellido(dto.getApellido());
        cliente.setEmail(emailNormalizado);
        cliente.setTelefono(dto.getTelefono());
        cliente.setDireccion(dto.getDireccion());
        return cliente;
    }

    /**
     * Normaliza un email para comparaciones y persistencia:
     * elimina espacios accidentales y unifica mayúsculas/minúsculas.
     */
    private String normalizarEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public ConfiguracionPuntosDTO obtenerConfiguracion() {
        ConfiguracionPuntos config = getConfig();
        ConfiguracionPuntosDTO dto = new ConfiguracionPuntosDTO();
        dto.setPuntosParaVip(config.getPuntosParaVip());
        dto.setPesosPorPunto(config.getPesosPorPunto());
        return dto;
    }

    public ConfiguracionPuntosDTO actualizarConfiguracion(ConfiguracionPuntosDTO dto) {
        if (dto.getPuntosParaVip() <= 0) {
            throw new ValoresInvalidosException("Los puntos para VIP deben ser mayor a 0");
        }
        if (!Double.isFinite(dto.getPesosPorPunto()) || dto.getPesosPorPunto() <= 0) {
            throw new ValoresInvalidosException("Los pesos por punto deben ser mayor a 0");
        }
        ConfiguracionPuntos config = getConfig();
        config.setPuntosParaVip(dto.getPuntosParaVip());
        config.setPesosPorPunto(dto.getPesosPorPunto());
        configuracionPuntosRepository.save(config);
        return dto;
    }

    @Override
    public PerfilConHistorialDTO obtenerPerfilConHistorial(String email) {
        // 1. Buscar cliente por email
        Cliente cliente = clienteRepository.findFirstByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con email: " + email));

        // 2. Buscar todas sus ventas
        List<Venta> ventas = ventaRepository.findByClienteIdCliente(cliente.getIdCliente());

        // 3. Convertir ventas a DTOs (reutilizando la lógica de VentaService)
        List<VentaResponseDTO> historial = ventas.stream()
                .map(this::convertirVentaADTO)
                .toList();

        // 4. Construir respuesta (incluye la meta VIP vigente para la barra de progreso)
        ConfiguracionPuntos config = getConfig();
        PerfilConHistorialDTO perfil = new PerfilConHistorialDTO();
        perfil.setIdCliente(cliente.getIdCliente());
        perfil.setNombre(cliente.getNombre());
        perfil.setApellido(cliente.getApellido());
        perfil.setEmail(cliente.getEmail());
        perfil.setTelefono(cliente.getTelefono());
        perfil.setDireccion(cliente.getDireccion());
        perfil.setEsVip(cliente.isEsVip());
        perfil.setPuntosAcumulados(cliente.getPuntosAcumulados());
        perfil.setPuntosParaVip(config.getPuntosParaVip());
        perfil.setPesosPorPunto(config.getPesosPorPunto());
        perfil.setFechaRegistro(cliente.getFechaRegistro());
        perfil.setHistorialCompras(historial);

        return perfil;
    }

    // ✅ Método auxiliar para convertir Venta a VentaResponseDTO
    private VentaResponseDTO convertirVentaADTO(Venta venta) {
        VentaResponseDTO dto = new VentaResponseDTO();
        dto.setIdVenta(venta.getIdVenta());
        dto.setFecha(venta.getFecha());
        dto.setEstado(venta.getEstado());
        dto.setMetodoPago(venta.getMetodoPago());
        dto.setSubtotal(venta.getSubtotal());
        dto.setDescuento(venta.getDescuento());
        dto.setTotal(venta.getTotal());

        if (venta.getCliente() != null) {
            dto.setIdCliente(venta.getCliente().getIdCliente());
            dto.setNombreCliente(venta.getCliente().getNombre());
            dto.setApellidoCliente(venta.getCliente().getApellido());
            dto.setEmailCliente(venta.getCliente().getEmail());
        }

        if (venta.getDetalles() != null) {
            dto.setDetalles(venta.getDetalles().stream()
                    .filter(detalle -> detalle != null)
                    .map(this::convertirDetalleADTO)
                    .filter(detalle -> detalle != null)
                    .toList());
        } else {
            dto.setDetalles(List.of());
        }

        return dto;
    }

    // ✅ Método auxiliar para convertir DetalleVenta a DetalleVentaResponseDTO
    private DetalleVentaResponseDTO convertirDetalleADTO(DetalleVenta detalle) {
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
        double precioUnitario = detalle.getPrecioUnitario() != null ? detalle.getPrecioUnitario() : 0.0;
        double subtotalDetalle = detalle.getSubtotal() != null
                ? detalle.getSubtotal()
                : precioUnitario * detalle.getCantidad();
        dto.setPrecioUnitario(precioUnitario);
        dto.setSubtotalDetalle(subtotalDetalle);
        dto.setSubtotal(subtotalDetalle);
        return dto;
    }



    private ConfiguracionPuntos getConfig() {
        return configuracionPuntosRepository.findById(CONFIG_ID).orElseGet(() -> {
            ConfiguracionPuntos config = new ConfiguracionPuntos();
            config.setId(CONFIG_ID);
            config.setPuntosParaVip(100);
            config.setPesosPorPunto(10.0);
            return configuracionPuntosRepository.save(config);
        });
    }

    public int calcularPuntosPorMonto(double total) {
        double pesosPorPunto = getConfig().getPesosPorPunto();
        // Configuración inválida (0 o negativa): evita división por cero y
        // puntos negativos/infinitos. Sin configuración válida no se otorgan puntos.
        if (pesosPorPunto <= 0 || Double.isNaN(pesosPorPunto) || Double.isInfinite(pesosPorPunto)) {
            return 0;
        }
        return (int) (total / pesosPorPunto);
    }

    @Override
    public ClienteResponseDTO guardar(ClienteRequestDTO dto) {
        String email = normalizarEmail(dto.getEmail());
        Optional<Cliente> existente = clienteRepository.findFirstByEmail(email);

        // Solo un cliente ACTIVO bloquea la creación: un cliente dado de baja
        // (borrado lógico) se reactiva para no duplicar registros ni perder historial.
        if (existente.isPresent() && existente.get().isActivo()) {
            throw new EmailYaExistenteException("El email ya está registrado");
        }

        // Si no hay una fila de cliente que reactivar, el email tampoco puede
        // pertenecer ya a un usuario: evitamos identidades duplicadas.
        if (existente.isEmpty() && usuarioRepository.existsByEmail(email)) {
            throw new EmailYaExistenteException("El email ya está registrado");
        }

        if (existente.isPresent()) {
            Cliente reactivado = existente.get();
            reactivado.setNombre(dto.getNombre());
            reactivado.setApellido(dto.getApellido());
            reactivado.setEmail(email);
            reactivado.setTelefono(dto.getTelefono());
            reactivado.setDireccion(dto.getDireccion());
            reactivado.setActivo(true);
            return toDTO(clienteRepository.save(reactivado));
        }

        Cliente cliente = toEntity(dto, email);
        cliente.setFechaRegistro(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
        cliente.setEsVip(false);
        cliente.setPuntosAcumulados(0);
        cliente.setActivo(true);
        try {
            Cliente guardado = clienteRepository.save(cliente);
            clienteRepository.flush();
            return toDTO(guardado);
        } catch (DataIntegrityViolationException ex) {
            // Otra petición concurrente ganó la carrera del alta (el email
            // tiene restricción única). Devolvemos el cliente ya persistido en
            // lugar de crear un duplicado o propagar un 500.
            return clienteRepository.findFirstByEmail(email)
                    .map(this::toDTO)
                    .orElseThrow(() -> new EmailYaExistenteException("El email ya está registrado"));
        }
    }

    @Override
    public Optional<ClienteResponseDTO> buscarPorId(Long id) {
        return Optional.of(clienteRepository.findById(id)
                .map(this::toDTO)
                .orElseThrow(() -> new ResourceNotFoundException(CLIENTE_NO_ENCONTRADO + id)));
    }

    @Override
    public List<ClienteResponseDTO> listarTodos() {
        // Más recientes primero: mismo criterio descendente que Ventas.
        return clienteRepository.findByActivoTrueOrderByIdClienteDesc().stream()
                .map(this::toDTO)
                .toList();
    }

    @Override
    @Transactional
    public ClienteResponseDTO actualizar(Long id, ClienteRequestDTO dto) {
        validarOwnershipCliente(id);

        Cliente existente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CLIENTE_NO_ENCONTRADO + id));

        String email = normalizarEmail(dto.getEmail());
        Optional<Cliente> clienteConEmail = clienteRepository.findFirstByEmail(email);
        if (clienteConEmail.isPresent() && clienteConEmail.get().isActivo()
                && !clienteConEmail.get().getIdCliente().equals(id)) {
            throw new EmailEnUsoException("El email ya está en uso por otro cliente");
        }

        // El email es un campo compartido con el Usuario vinculado. Validamos
        // que no colisione con OTRO usuario antes de propagarlo.
        // La relación inversa puede no estar inicializada en el contexto de
        // persistencia actual; en ese caso se resuelve por la FK propietaria.
        Usuario usuarioAsociado = existente.getUsuario();
        if (usuarioAsociado == null) {
            usuarioAsociado = usuarioRepository.findByClienteIdCliente(existente.getIdCliente())
                    .orElse(null);
        }
        Optional<Usuario> usuarioConEmail = usuarioRepository.findByEmail(email);
        if (usuarioConEmail.isPresent()) {
            Usuario usuario = usuarioConEmail.get();
            if (usuarioAsociado == null
                    || !usuario.getIdUsuario().equals(usuarioAsociado.getIdUsuario())) {
                throw new EmailEnUsoException("El email ya está en uso por otro usuario");
            }
        }

        existente.setNombre(dto.getNombre());
        existente.setApellido(dto.getApellido());
        existente.setEmail(email);
        existente.setTelefono(dto.getTelefono());
        existente.setDireccion(dto.getDireccion());
        Cliente guardado = clienteRepository.save(existente);

        // Sincronización atómica: el Usuario vinculado se actualiza en la misma
        // transacción, de modo que la pestaña Usuarios refleja los cambios
        // realizados desde la ficha del Cliente (o se revierte todo junto).
        sincronizarUsuarioAsociado(guardado, usuarioAsociado);

        return toDTO(guardado);
    }

    /**
     * Propaga los campos compartidos del Cliente hacia su Usuario. No toca
     * credenciales, rol ni estado de la cuenta: solo datos de perfil.
     */
    private void sincronizarUsuarioAsociado(Cliente cliente, Usuario usuario) {
        if (usuario == null) {
            return;
        }
        usuario.setNombre(cliente.getNombre());
        usuario.setApellido(cliente.getApellido());
        usuario.setEmail(cliente.getEmail());
        usuarioRepository.save(usuario);
    }

    @Override

    public void eliminar(Long id) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CLIENTE_NO_ENCONTRADO + id));

        // Desvincular el usuario antes del borrado lógico: evita que una cuenta
        // siga apuntando a un cliente inactivo y que sus compras queden huérfanas.
        Usuario usuario = cliente.getUsuario();
        if (usuario != null) {
            usuario.setCliente(null);
            usuarioRepository.save(usuario);
            cliente.setUsuario(null);
        }

        cliente.setActivo(false);
        clienteRepository.save(cliente);
    }


    @Override
    public List<ClienteResponseDTO> buscarPorNombre(String nombre) {
        return clienteRepository.findByNombreContainingIgnoreCase(nombre).stream().map(this::toDTO).toList();
    }

    @Override
    public Optional<ClienteResponseDTO> buscarPorEmail(String email) {
        return clienteRepository.findFirstByEmail(email).map(this::toDTO);
    }

    @Override
    public List<ClienteResponseDTO> listarVip() {
        return clienteRepository.findByEsVipTrue().stream().map(this::toDTO).toList();
    }

    @Override
    public ClienteResponseDTO agregarPuntos(Long id, int puntos) {
        if (puntos <= 0) {
            throw new PuntosInvalidosException("Los puntos deben ser un valor positivo");
        }
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CLIENTE_NO_ENCONTRADO + id));

        cliente.setPuntosAcumulados(cliente.getPuntosAcumulados() + puntos);

        if (!cliente.isEsVip() && cliente.getPuntosAcumulados() >= getConfig().getPuntosParaVip()) {
            cliente.setEsVip(true);
        }

        return toDTO(clienteRepository.save(cliente));
    }

    /**
     * Defensa en profundidad de propiedad para la ficha comercial: un usuario
     * no staff solo puede modificar el cliente vinculado a su propia cuenta.
     */
    private void validarOwnershipCliente(Long idCliente) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return;
        }
        boolean esStaff = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())
                        || "ROLE_EMPLEADO".equals(a.getAuthority()));
        if (esStaff) {
            return;
        }

        Long propioId = clienteRepository.findFirstByEmail(auth.getName())
                .map(Cliente::getIdCliente)
                .orElse(null);
        if (propioId == null) {
            propioId = usuarioRepository.findByEmail(auth.getName())
                    .map(Usuario::getCliente)
                    .filter(c -> c != null)
                    .map(Cliente::getIdCliente)
                    .orElse(null);
        }
        if (propioId == null || !propioId.equals(idCliente)) {
            throw new AccessDeniedException("No podés modificar los datos de otro cliente");
        }
    }

    @Override
    public ClienteResponseDTO restarPuntos(Long id, int puntos) {
        if (puntos <= 0) {
            throw new PuntosInvalidosException("Los puntos deben ser un valor positivo");
        }
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(CLIENTE_NO_ENCONTRADO + id));

        int nuevosPuntos = Math.max(0, cliente.getPuntosAcumulados() - puntos);
        cliente.setPuntosAcumulados(nuevosPuntos);

        if (cliente.isEsVip() && nuevosPuntos < getConfig().getPuntosParaVip()) {
            cliente.setEsVip(false);
        }

        return toDTO(clienteRepository.save(cliente));
    }
}
