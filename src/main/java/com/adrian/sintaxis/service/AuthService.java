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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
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
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AuthService {

    // Constante para el mensaje de error de usuario no encontrado
    private static final String USUARIO_NO_ENCONTRADO = "Usuario no encontrado";
    // Mensaje único para login: no distingue entre email inexistente y
    // contraseña incorrecta, evitando la enumeración de cuentas.
    private static final String CREDENCIALES_INVALIDAS = "Credenciales inválidas";
    // Mensaje único para el restablecimiento de contraseña. Reutilizarlo en
    // TODOS los fallos (email inexistente, sin código, expirado, bloqueado o
    // incorrecto) impide enumerar qué cuentas existen observando las respuestas.
    private static final String CODIGO_RECUPERACION_INVALIDO = "Código de recuperación inválido o expirado";
    // El registro público jamás debe leer dto.getRol(). Este es el único rol
    // permitido para un alta autoservicio.
    private static final Rol ROL_REGISTRO_PUBLICO = Rol.CLIENTE;
    private static final int MAX_RESET_ATTEMPTS = 5;
    private static final long RESET_REQUEST_COOLDOWN_MS = 60_000L;
    // Token de recuperación: 32 bytes aleatorios → 64 caracteres hexadecimales.
    private static final int RESET_TOKEN_BYTES = 32;

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final TokenBlacklistService tokenBlacklistService;

    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, Long> resetRequestTimestamps = new ConcurrentHashMap<>();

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
        // el navegador (ADMIN, EMPLEADO o ROLE_*) se ignora para impedir
        // escaladas de privilegios. Nunca se lee dto.getRol() en este flujo.
        Usuario usuario = crearUsuarioInterno(dto, ROL_REGISTRO_PUBLICO);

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
        return toUsuarioResponseDTO(usuario);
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
        usuario.setApellido(dto.getApellido());
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
        usuario.setRol(rol);
        usuario.setActivo(true);

        try {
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
                clienteRepository.flush();
                usuario.setCliente(nuevoCliente);
            }

            Usuario guardado = usuarioRepository.save(usuario);
            usuarioRepository.flush();
            return guardado;
        } catch (DataIntegrityViolationException ex) {
            // La restricción única de email (Cliente y Usuario) resuelve carreras
            // concurrentes: el alta perdedora se traduce a 409 sin emitir un
            // token para la cuenta que ganó.
            throw new EmailYaExistenteException("El email ya está registrado");
        }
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
            String tokenReset = generarTokenReset();
            usuario.setResetToken(hashResetToken(tokenReset));
            usuario.setResetTokenAttempts(0);
            usuario.setResetTokenExpiry(
                    LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")).plusMinutes(10));
            usuarioRepository.save(usuario);
        });
    }

    /**
     * Genera un token de recuperación aleatorio y de alta entropía:
     * 32 bytes de {@link SecureRandom} codificados como 64 caracteres
     * hexadecimales. Nunca se registra en logs ni se devuelve al cliente.
     */
    private String generarTokenReset() {
        byte[] bytes = new byte[RESET_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    @Transactional(dontRollbackOn = ResetTokenInvalidoException.class)
    public void resetPassword(ResetPasswordDTO dto) {
        String email = normalizarEmail(dto.getEmail());
        Usuario usuario = usuarioRepository.findByEmail(email)
                .orElseThrow(() -> new ResetTokenInvalidoException(
                        CODIGO_RECUPERACION_INVALIDO));

        LocalDateTime expiracion = usuario.getResetTokenExpiry();
        if (usuario.getResetToken() == null || expiracion == null) {
            throw new ResetTokenInvalidoException(CODIGO_RECUPERACION_INVALIDO);
        }

        if (expiracion.isBefore(LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")))) {
            limpiarCodigoRecuperacion(usuario);
            usuarioRepository.save(usuario);
            throw new ResetTokenInvalidoException(CODIGO_RECUPERACION_INVALIDO);
        }

        if (usuario.getResetTokenAttempts() >= MAX_RESET_ATTEMPTS) {
            limpiarCodigoRecuperacion(usuario);
            usuarioRepository.save(usuario);
            throw new ResetTokenInvalidoException(CODIGO_RECUPERACION_INVALIDO);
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
            throw new ResetTokenInvalidoException(CODIGO_RECUPERACION_INVALIDO);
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
        // Normalizamos el email para que el login sea consistente con el alta
        // (trim + minúsculas) sin alterar la contraseña.
        String email = normalizarEmail(dto.getEmail());
        if (email == null || email.isBlank()) {
            throw new BadCredentialsException(CREDENCIALES_INVALIDAS);
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, dto.getPassword())
            );
        } catch (BadCredentialsException | UsernameNotFoundException ex) {
            // Mismo mensaje para usuario inexistente y contraseña incorrecta:
            // no se revela si el email está registrado.
            throw new BadCredentialsException(CREDENCIALES_INVALIDAS, ex);
        }

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BadCredentialsException(CREDENCIALES_INVALIDAS);
        }

        // Se recarga el UserDetails: ProviderManager borra las credenciales del
        // principal autenticado y la huella "tv" del JWT necesita el hash real
        // de la contraseña. Si el usuario desaparece, no se filtra su ausencia.
        UserDetails userDetails;
        try {
            userDetails = userDetailsService.loadUserByUsername(email);
        } catch (UsernameNotFoundException ex) {
            throw new BadCredentialsException(CREDENCIALES_INVALIDAS, ex);
        }

        Usuario usuario = usuarioRepository.findByEmail(email)
                // Defensa en profundidad: si el usuario desaparece entre la
                // autenticación y la respuesta, tampoco se filtra su inexistencia.
                .orElseThrow(() -> new BadCredentialsException(CREDENCIALES_INVALIDAS));

        String token = jwtService.generarToken(userDetails);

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
                .map(this::toUsuarioResponseDTO)
                .toList();
    }

    public UsuarioResponseDTO obtenerUsuarioPorId(Long id) {
        Usuario u = usuarioRepository.findById(id)
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO + " con id: " + id));
        return toUsuarioResponseDTO(u);
    }

    @Transactional
    public UsuarioResponseDTO actualizarUsuario(Long id, UsuarioUpdateDTO dto) {
        validarOwnershipUsuario(id);

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new UsuarioNoEncontradoException(USUARIO_NO_ENCONTRADO + " con id: " + id));

        String email = normalizarEmail(dto.getEmail());
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("El email es obligatorio");
        }

        // Validar si el email cambió y si ya existe en otro usuario o cliente.
        // La comparación es insensible a mayúsculas/minúsculas y se persiste
        // siempre normalizado.
        if (!email.equalsIgnoreCase(usuario.getEmail())) {
            validarEmailDisponibleParaActualizacion(usuario, email);
        }
        usuario.setEmail(email);

        usuario.setNombre(dto.getNombre());
        // El apellido es opcional en la actualización para no romper clientes
        // antiguos del API; si se envía, se actualiza también en el perfil
        // comercial asociado para que admin y ficha del cliente no diverjan.
        if (dto.getApellido() != null) {
            usuario.setApellido(dto.getApellido());
        }
        // Solo un ADMIN puede activar o desactivar cuentas. Un usuario que edita
        // su propio perfil no puede cambiar su estado activo.
        if (dto.isActivo() != usuario.isActivo()) {
            validarAdminAutenticado("Solo un administrador puede cambiar el estado activo de un usuario");
        }
        usuario.setActivo(dto.isActivo());

        // El rol solo puede cambiarlo un ADMIN autenticado. Aunque el endpoint
        // ya está protegido con @PreAuthorize, se aplica defensa en profundidad
        // en la capa de servicio para cualquier otro invocador.
        Rol rol = parsearRol(dto.getRol());
        validarCambioRolAutorizado(usuario.getRol(), rol);
        usuario.setRol(rol);

        // Si se provee password nueva (no nula y no vacía), encriptarla y actualizarla
        if (dto.getPassword() != null && !dto.getPassword().trim().isEmpty()) {
            if (dto.getPassword().length() < 6) {
                throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres");
            }
            usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
        }

        usuarioRepository.save(usuario);
        sincronizarClienteAsociado(usuario, dto);

        return toUsuarioResponseDTO(usuario);
    }

    /**
     * Propaga al perfil comercial (Cliente) los campos compartidos editados
     * desde el usuario. La escritura ocurre dentro de la misma transacción que
     * el guardado del usuario, por lo que ambas entidades se confirman o se
     * revierten juntas.
     *
     * Los campos de contacto solo se sobrescriben cuando vienen informados;
     * así, editar un usuario sin teléfono/dirección no borra los datos que el
     * cliente cargó desde su propia ficha.
     */
    private void sincronizarClienteAsociado(Usuario usuario, UsuarioUpdateDTO dto) {
        Cliente cliente = usuario.getCliente();
        if (cliente == null) {
            return;
        }

        cliente.setNombre(usuario.getNombre());
        if (dto.getApellido() != null) {
            cliente.setApellido(usuario.getApellido());
        }
        cliente.setEmail(usuario.getEmail());
        if (dto.getTelefono() != null) {
            cliente.setTelefono(dto.getTelefono());
        }
        if (dto.getDireccion() != null) {
            cliente.setDireccion(dto.getDireccion());
        }

        clienteRepository.save(cliente);
    }

    /**
     * Mapea un Usuario a su DTO de administración. Los datos de contacto se
     * proyectan desde el Cliente asociado para que la pestaña "Usuarios"
     * refleje siempre la misma fuente de verdad que la pestaña "Clientes".
     */
    private UsuarioResponseDTO toUsuarioResponseDTO(Usuario usuario) {
        UsuarioResponseDTO dto = new UsuarioResponseDTO(
                usuario.getIdUsuario(),
                usuario.getNombre(),
                usuario.getApellido(),
                usuario.getEmail(),
                usuario.getRol() != null ? usuario.getRol().name() : "CLIENTE",
                usuario.isActivo());

        Cliente cliente = usuario.getCliente();
        if (cliente != null) {
            dto.setIdCliente(cliente.getIdCliente());
            dto.setTelefono(cliente.getTelefono());
            dto.setDireccion(cliente.getDireccion());
        }

        return dto;
    }

    /**
     * Impide reutilizar un email ya registrado por otro usuario o por otro
     * perfil de cliente no vinculado. El propio usuario/cliente actual no
     * cuenta como conflicto.
     */
    private void validarEmailDisponibleParaActualizacion(Usuario usuario, String email) {
        usuarioRepository.findByEmail(email)
                .filter(otro -> !otro.getIdUsuario().equals(usuario.getIdUsuario()))
                .ifPresent(otro -> {
                    throw new EmailYaExistenteException("Ya existe otro usuario con ese email");
                });

        Cliente clienteActual = usuario.getCliente();
        clienteRepository.findFirstByEmailIgnoreCaseOrderByActivoDescIdClienteDesc(email)
                .filter(otro -> clienteActual == null
                        || !otro.getIdCliente().equals(clienteActual.getIdCliente()))
                .ifPresent(otro -> {
                    throw new EmailYaExistenteException("Ya existe un cliente con ese email");
                });
    }

    /**
     * Un cambio de rol es una operación privilegiada. Solo un ADMIN puede
     * ejecutarla; sin un ADMIN en el contexto de seguridad se rechaza.
     */
    private void validarCambioRolAutorizado(Rol rolActual, Rol rolNuevo) {
        if (rolActual == rolNuevo) {
            return;
        }
        validarAdminAutenticado("Solo un administrador puede cambiar el rol de un usuario");
    }

    private void validarAdminAutenticado(String mensaje) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean esAdmin = authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!esAdmin) {
            throw new AccessDeniedException(mensaje);
        }
    }

    /**
     * Defensa en profundidad de propiedad: si hay un usuario autenticado que no
     * es ADMIN/EMPLEADO, solo puede actualizar su propia cuenta. Las llamadas
     * directas al servicio sin contexto de seguridad (jobs/tests unitarios)
     * conservan el comportamiento previo.
     */
    private void validarOwnershipUsuario(Long idObjetivo) {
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
        Usuario actor = usuarioRepository.findByEmail(auth.getName()).orElse(null);
        if (actor == null || actor.getIdUsuario() == null
                || !actor.getIdUsuario().equals(idObjetivo)) {
            throw new AccessDeniedException("No podés modificar los datos de otro usuario");
        }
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