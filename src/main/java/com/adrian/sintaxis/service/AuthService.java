package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.*;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.security.JwtService;
import com.adrian.sintaxis.security.TokenBlacklistService;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.adrian.sintaxis.exception.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    // Constante para el mensaje de error de usuario no encontrado
    private static final String USUARIO_NO_ENCONTRADO = "Usuario no encontrado";
    private static final int MAX_RESET_ATTEMPTS = 5;
    private static final long RESET_REQUEST_COOLDOWN_MS = 60_000L;

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final TokenBlacklistService tokenBlacklistService;

    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, Long> resetRequestTimestamps = new ConcurrentHashMap<>();

    /**
     * Solo para desarrollo local, donde no hay proveedor de email configurado.
     * En producción debe permanecer en false para no filtrar códigos por logs.
     */
    @Value("${app.security.reset-code-logging:false}")
    private boolean resetCodeLoggingEnabled;


    public LogoutResponseDTO logout(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new UsuarioNoEncontradoException("Token no válido");
        }

        String token = authHeader.substring(7);

        // Si la revocación falla, el logout NO debe responder 200: el token
        // seguiría siendo válido y el usuario creería que cerró sesión.
        tokenBlacklistService.addToBlacklist(token);
        return new LogoutResponseDTO("Sesión cerrada exitosamente", true);
    }

    @Transactional
    public AuthResponseDTO register(@Valid RegisterRequestDTO dto) {
        // El registro público SIEMPRE crea un CLIENTE. Cualquier rol enviado por
        // el navegador se ignora para impedir escaladas de privilegios.
        Usuario usuario = crearUsuarioInterno(dto, Rol.CLIENTE);

        UserDetails userDetails = userDetailsService.loadUserByUsername(usuario.getEmail());
        String token = jwtService.generarToken(userDetails);

        //  Devolver respuesta con datos del cliente
        return buildAuthResponse(token, usuario);
    }

    /**
     * Creación de usuarios de backoffice (ADMIN / EMPLEADO / CLIENTE).
     * Solo debe invocarse desde un endpoint protegido con ROLE_ADMIN.
     */
    @Transactional
    public UsuarioResponseDTO crearUsuarioAdmin(@Valid RegisterRequestDTO dto) {
        Rol rol = parsearRol(dto.getRol());
        Usuario usuario = crearUsuarioInterno(dto, rol);
        return new UsuarioResponseDTO(
                usuario.getIdUsuario(),
                usuario.getNombre(),
                usuario.getEmail(),
                usuario.getRol().name(),
                usuario.isActivo());
    }

    private Rol parsearRol(String rolSolicitado) {
        try {
            String rolStr = rolSolicitado.toUpperCase(Locale.ROOT);
            if (rolStr.startsWith("ROLE_")) {
                rolStr = rolStr.substring(5);
            }
            return Rol.valueOf(rolStr);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new RolInvalidoException("Rol inválido. Los valores permitidos son: ADMIN, EMPLEADO, CLIENTE");
        }
    }

    private Usuario crearUsuarioInterno(RegisterRequestDTO dto, Rol rol) {
        // Normalizamos siempre el email antes de comparar o persistir.
        String email = normalizarEmail(dto.getEmail());

        // Evitar emails duplicados (normalizados y sin distinguir mayúsculas).
        if (usuarioRepository.existsByEmail(email)
                || clienteRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailYaExistenteException("El email ya está registrado");
        }

        Usuario usuario = new Usuario();
        usuario.setNombre(dto.getNombre());
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
        usuario.setRol(rol);
        usuario.setActivo(true);

        // Solo los clientes tienen perfil comercial. Siempre se crea uno nuevo:
        // el idCliente enviado por el navegador nunca se usa para apropiarse de
        // un perfil existente (esa asociación solo se hace desde el endpoint ADMIN).
        if (rol == Rol.CLIENTE) {
            Cliente nuevoCliente = new Cliente();
            nuevoCliente.setNombre(dto.getNombre());
            nuevoCliente.setApellido(dto.getApellido() != null ? dto.getApellido() : "");
            nuevoCliente.setEmail(email);
            nuevoCliente.setTelefono(dto.getTelefono() != null ? dto.getTelefono() : "");
            nuevoCliente.setDireccion(dto.getDireccion() != null ? dto.getDireccion() : "");
            nuevoCliente.setFechaRegistro(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")));
            nuevoCliente.setEsVip(false);
            nuevoCliente.setPuntosAcumulados(0);
            nuevoCliente.setActivo(true);

            clienteRepository.save(nuevoCliente);
            usuario.setCliente(nuevoCliente);
        }

        return usuarioRepository.save(usuario);
    }

    /**
     * Normaliza un email para comparaciones y persistencia:
     * elimina espacios accidentales y unifica mayúsculas/minúsculas.
     */
    private String normalizarEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public void cambiarPassword(String email, CambiarPasswordDTO dto) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO));

        if (!passwordEncoder.matches(dto.getPasswordActual(), usuario.getPassword())) {
            throw new PasswordIncorrectaException("La contraseña actual es incorrecta");
        }

        usuario.setPassword(passwordEncoder.encode(dto.getPasswordNueva()));
        // Un cambio de contraseña invalida cualquier código de recuperación
        // pendiente y, por la huella "tv" del JWT, todos los tokens emitidos.
        limpiarCodigoRecuperacion(usuario);
        usuarioRepository.save(usuario);
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequestDTO dto) {
        String email = normalizarEmail(dto.getEmail());
        if (email == null || email.isBlank()) {
            return;
        }

        // Anti-abuso: un nuevo código por cuenta como máximo cada 60 segundos.
        long now = System.currentTimeMillis();
        Long ultimaSolicitud = resetRequestTimestamps.put(email, now);
        if (ultimaSolicitud != null && now - ultimaSolicitud < RESET_REQUEST_COOLDOWN_MS) {
            return;
        }

        // No revelamos si el email existe: la respuesta HTTP es idéntica.
        usuarioRepository.findByEmail(email).ifPresent(usuario -> {
            String codigoOtp = String.format("%06d", secureRandom.nextInt(1_000_000));
            usuario.setResetToken(hashResetToken(codigoOtp));
            usuario.setResetTokenAttempts(0);
            usuario.setResetTokenExpiry(
                    LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")).plusMinutes(10));
            usuarioRepository.save(usuario);

            // El código se guarda hasheado. El log solo existe para desarrollo
            // local y está deshabilitado por defecto en producción.
            if (resetCodeLoggingEnabled) {
                log.warn("🔑 [RECUPERACIÓN DE CONTRASEÑA] Código para {}: {} (válido 10 minutos)",
                        usuario.getEmail(), codigoOtp);
            }
        });
    }

    @Transactional(dontRollbackOn = TokenInvalidoException.class)
    public void resetPassword(ResetPasswordDTO dto) {
        String email = normalizarEmail(dto.getEmail());
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new TokenInvalidoException(
                        "Código de recuperación inválido o expirado"));

        LocalDateTime expiracion = usuario.getResetTokenExpiry();
        if (usuario.getResetToken() == null || expiracion == null) {
            throw new TokenInvalidoException("Código de recuperación inválido o expirado");
        }

        if (expiracion.isBefore(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")))) {
            limpiarCodigoRecuperacion(usuario);
            usuarioRepository.save(usuario);
            throw new TokenInvalidoException("El código de recuperación ha expirado. Solicite uno nuevo.");
        }

        if (usuario.getResetTokenAttempts() >= MAX_RESET_ATTEMPTS) {
            limpiarCodigoRecuperacion(usuario);
            usuarioRepository.save(usuario);
            throw new TokenInvalidoException("El código fue bloqueado por demasiados intentos. Solicite uno nuevo.");
        }

        String recibido = hashResetToken(dto.getToken());
        boolean coincide = MessageDigest.isEqual(
                recibido.getBytes(StandardCharsets.UTF_8),
                usuario.getResetToken().getBytes(StandardCharsets.UTF_8));

        if (!coincide) {
            usuario.setResetTokenAttempts(usuario.getResetTokenAttempts() + 1);
            boolean bloqueado = usuario.getResetTokenAttempts() >= MAX_RESET_ATTEMPTS;
            if (bloqueado) {
                limpiarCodigoRecuperacion(usuario);
            }
            usuarioRepository.save(usuario);
            if (bloqueado) {
                throw new TokenInvalidoException(
                        "El código fue bloqueado por demasiados intentos. Solicite uno nuevo.");
            }
            throw new TokenInvalidoException("Código de recuperación inválido o expirado");
        }

        usuario.setPassword(passwordEncoder.encode(dto.getPasswordNueva()));
        limpiarCodigoRecuperacion(usuario);
        usuarioRepository.save(usuario);
        resetRequestTimestamps.remove(email);
    }

    private void limpiarCodigoRecuperacion(Usuario usuario) {
        usuario.setResetToken(null);
        usuario.setResetTokenExpiry(null);
        usuario.setResetTokenAttempts(0);
    }

    private String hashResetToken(String codigo) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return Base64.getEncoder().encodeToString(
                    digest.digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en la JVM", e);
        }
    }

    public PerfilResponseDTO perfil(String email) {
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO));

        PerfilResponseDTO dto = new PerfilResponseDTO();
        dto.setIdUsuario(usuario.getIdUsuario());
        dto.setNombre(usuario.getNombre());
        dto.setEmail(usuario.getEmail());
        dto.setRol(usuario.getRol().name());

        if (usuario.getCliente() != null) {
            dto.setIdCliente(usuario.getCliente().getIdCliente());
            dto.setNombreCliente(usuario.getCliente().getNombre());
            dto.setApellidoCliente(usuario.getCliente().getApellido());
            dto.setTelefono(usuario.getCliente().getTelefono());
            dto.setDireccion(usuario.getCliente().getDireccion());
            dto.setEsVip(usuario.getCliente().isEsVip());
            dto.setPuntosAcumulados(usuario.getCliente().getPuntosAcumulados());
        }

        return dto;
    }

    public AuthResponseDTO login(LoginRequestDTO dto) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.getEmail(), dto.getPassword())
        );

        UserDetails userDetails = userDetailsService.loadUserByUsername(dto.getEmail());
        String token = jwtService.generarToken(userDetails);

        Usuario usuario = usuarioRepository.findByEmail(dto.getEmail())
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO));

        // Devolver respuesta con datos del cliente
        return buildAuthResponse(token, usuario);
    }

    // ==================== ASOCIACIÓN CLIENTE ====================

    @Transactional
    public void asociarCliente(Long idUsuario, Long idCliente) {
        Usuario usuario = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new UsuarioNoEncontradoException("Usuario no encontrado con id: " + idUsuario));

        Cliente cliente = clienteRepository.findById(idCliente)
                .orElseThrow(() -> new ClienteNoEncontradoException("Cliente no encontrado con id: " + idCliente));

        // Si el usuario ya tiene un cliente, lo reemplaza
        usuario.setCliente(cliente);
        usuarioRepository.save(usuario);
    }

    public List<ClienteResponseDTO> clientesSinUsuario() {
        List<Cliente> clientes = clienteRepository.findAll().stream()
                .filter(c -> c.getUsuario() == null)
                .toList();

        return clientes.stream()
                .map(this::toClienteResponseDTO)
                .toList();
    }

    public List<UsuarioResponseDTO> listarUsuarios() {
        // Más recientes primero: mismo criterio descendente que Ventas y Clientes.
        return usuarioRepository.findAllByOrderByIdUsuarioDesc().stream()
                .map(u -> new UsuarioResponseDTO(
                        u.getIdUsuario(),
                        u.getNombre(),
                        u.getEmail(),
                        u.getRol() != null ? u.getRol().name() : "CLIENTE",
                        u.isActivo()
                ))
                .toList();
    }

    public UsuarioResponseDTO obtenerUsuarioPorId(Long id) {
        Usuario u = usuarioRepository.findById(id)
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO + " con id: " + id));
        return new UsuarioResponseDTO(
                u.getIdUsuario(),
                u.getNombre(),
                u.getEmail(),
                u.getRol() != null ? u.getRol().name() : "CLIENTE",
                u.isActivo()
        );
    }

    @Transactional
    public UsuarioResponseDTO actualizarUsuario(Long id, UsuarioUpdateDTO dto) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO + " con id: " + id));

        // Validar si el email cambió y si ya existe en otro usuario
        if (!usuario.getEmail().equalsIgnoreCase(dto.getEmail())) {
            if (usuarioRepository.existsByEmail(dto.getEmail())) {
                throw new EmailYaExistenteException("Ya existe otro usuario con ese email");
            }
            usuario.setEmail(dto.getEmail());
            // Si tiene cliente asociado, opcionalmente sincronizar su email si coincide
            if (usuario.getCliente() != null) {
                usuario.getCliente().setEmail(dto.getEmail());
                clienteRepository.save(usuario.getCliente());
            }
        }

        usuario.setNombre(dto.getNombre());
        usuario.setActivo(dto.isActivo());

        // Validar y actualizar rol
        Rol rol;
        try {
            String rolStr = dto.getRol().toUpperCase();
            if (rolStr.startsWith("ROLE_")) {
                rolStr = rolStr.substring(5);
            }
            rol = Rol.valueOf(rolStr);
        } catch (IllegalArgumentException e) {
            throw new RolInvalidoException("Rol inválido. Los valores permitidos son: ADMIN, EMPLEADO, CLIENTE");
        }
        usuario.setRol(rol);

        // Si se provee password nueva (no nula y no vacía), encriptarla y actualizarla
        if (dto.getPassword() != null && !dto.getPassword().trim().isEmpty()) {
            if (dto.getPassword().length() < 6) {
                throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres");
            }
            usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
        }

        usuarioRepository.save(usuario);

        return new UsuarioResponseDTO(
                usuario.getIdUsuario(),
                usuario.getNombre(),
                usuario.getEmail(),
                usuario.getRol().name(),
                usuario.isActivo()
        );
    }

    @Transactional
    public void eliminarUsuario(Long idUsuarioAEliminar, String emailAdminLogueado) {
        Usuario usuarioAEliminar = usuarioRepository.findById(idUsuarioAEliminar)
                .orElseThrow(() -> new UsuarioNoEncontradoException("Usuario no encontrado con id: " + idUsuarioAEliminar));

        if (usuarioAEliminar.getEmail().equalsIgnoreCase(emailAdminLogueado)) {
            throw new IllegalArgumentException("No puedes eliminar tu propia cuenta de administrador.");
        }

        // Si tiene un cliente asociado, rompemos la relación bidireccional limpiamente para evitar TransientObjectException / FK constraints
        if (usuarioAEliminar.getCliente() != null) {
            Cliente cliente = usuarioAEliminar.getCliente();
            cliente.setUsuario(null);
            usuarioAEliminar.setCliente(null);
            clienteRepository.save(cliente);
        }

        usuarioRepository.delete(usuarioAEliminar);
    }

    private ClienteResponseDTO toClienteResponseDTO(Cliente cliente) {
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

    /**
     * Construye la respuesta de autenticación con los datos del cliente asociado
     */
    private AuthResponseDTO buildAuthResponse(String token, Usuario usuario) {
        AuthResponseDTO response = new AuthResponseDTO(token, usuario.getEmail(), usuario.getRol().name());

        if (usuario.getCliente() != null) {
            Cliente cliente = usuario.getCliente();
            response.setIdCliente(cliente.getIdCliente());
            response.setNombreCliente(cliente.getNombre());
            response.setApellidoCliente(cliente.getApellido());
            response.setTelefono(cliente.getTelefono());
            response.setDireccion(cliente.getDireccion());
            response.setEsVip(cliente.isEsVip());
            response.setPuntosAcumulados(cliente.getPuntosAcumulados());
        }

        return response;
    }
}