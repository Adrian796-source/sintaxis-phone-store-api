package com.adrian.sintaxis.service;

import org.springframework.test.context.ActiveProfiles;

import com.adrian.sintaxis.dto.*;
import com.adrian.sintaxis.exception.EmailYaExistenteException;
import com.adrian.sintaxis.exception.RolInvalidoException;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.security.JwtService;
import com.adrian.sintaxis.security.TokenBlacklistService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("test")
class AuthServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private UserDetailsService userDetailsService;

    @Mock
    private TokenBlacklistService tokenBlacklistService;

    @InjectMocks
    private AuthService authService;

    private RegisterRequestDTO registerRequestDTO;
    private LoginRequestDTO loginRequestDTO;
    private CambiarPasswordDTO cambiarPasswordDTO;
    private Usuario usuario;
    private Cliente cliente;
    private UserDetails userDetails;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void setUp() {
        // Configurar Cliente
        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombre("Juan");
        cliente.setApellido("Perez");
        cliente.setEmail("juan@test.com");
        cliente.setTelefono("123456789");
        cliente.setDireccion("Calle Falsa 123");
        cliente.setFechaRegistro(LocalDateTime.now());
        cliente.setEsVip(false);
        cliente.setPuntosAcumulados(0);
        cliente.setActivo(true);

        // Configurar Usuario
        usuario = new Usuario();
        usuario.setIdUsuario(1L);
        usuario.setNombre("Juan");
        usuario.setEmail("juan@test.com");
        usuario.setPassword("encodedPassword");
        usuario.setRol(Rol.CLIENTE);
        usuario.setActivo(true);
        usuario.setCliente(cliente);

        // Configurar RegisterRequestDTO
        registerRequestDTO = new RegisterRequestDTO();
        registerRequestDTO.setNombre("Juan");
        registerRequestDTO.setApellido("Perez");
        registerRequestDTO.setEmail("juan@test.com");
        registerRequestDTO.setPassword("password123");
        registerRequestDTO.setRol("CLIENTE");
        registerRequestDTO.setTelefono("123456789");
        registerRequestDTO.setDireccion("Calle Falsa 123");
        registerRequestDTO.setIdCliente(null);

        // Configurar LoginRequestDTO
        loginRequestDTO = new LoginRequestDTO();
        loginRequestDTO.setEmail("juan@test.com");
        loginRequestDTO.setPassword("password123");

        // Configurar CambiarPasswordDTO
        cambiarPasswordDTO = new CambiarPasswordDTO();
        cambiarPasswordDTO.setPasswordActual("oldPassword");
        cambiarPasswordDTO.setPasswordNueva("newPassword123");

        // Configurar UserDetails
        userDetails = org.springframework.security.core.userdetails.User
                .withUsername("juan@test.com")
                .password("password")
                .roles("USER")
                .build();
    }

    // ==================== TESTS LOGIN ====================

    @Test
    void login_ShouldReturnToken_WhenValid() {
        String mockToken = "mocked-jwt-token";
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities());

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(authentication);
        when(userDetailsService.loadUserByUsername("juan@test.com"))
                .thenReturn(userDetails);
        when(jwtService.generarToken(userDetails))
                .thenReturn(mockToken);
        when(usuarioRepository.findByEmail("juan@test.com"))
                .thenReturn(Optional.of(usuario));

        AuthResponseDTO response = authService.login(loginRequestDTO);

        assertNotNull(response);
        assertEquals(mockToken, response.getToken());
        assertEquals("juan@test.com", response.getEmail());
        assertEquals("CLIENTE", response.getRol());
        assertEquals(1L, response.getIdCliente());

        verify(authenticationManager, times(1))
                .authenticate(any(UsernamePasswordAuthenticationToken.class));
        verify(jwtService, times(1))
                .generarToken(userDetails);
        verify(usuarioRepository, times(1))
                .findByEmail("juan@test.com");
        verify(userDetailsService, times(1)).loadUserByUsername("juan@test.com");
    }

    @Test
    void login_ShouldRejectBlankEmailWithGenericError() {
        loginRequestDTO.setEmail("   ");

        assertThatThrownBy(() -> authService.login(loginRequestDTO))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Credenciales inválidas");

        verifyNoInteractions(authenticationManager, jwtService);
    }

    @Test
    void login_ShouldThrowGenericBadCredentials_WhenUserDoesNotExist() {
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new UsernameNotFoundException("Usuario no encontrado: juan@test.com"));

        assertThatThrownBy(() -> authService.login(loginRequestDTO))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Credenciales inválidas");

        verifyNoInteractions(jwtService);
        verify(usuarioRepository, never()).findByEmail(anyString());
    }

    @Test
    void login_ShouldThrowGenericBadCredentials_WhenPasswordIsIncorrect() {
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(loginRequestDTO))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Credenciales inválidas");

        verifyNoInteractions(jwtService);
        verify(usuarioRepository, never()).findByEmail(anyString());
    }

    @Test
    void login_ShouldNotRevealMissingUserAfterSuccessfulAuthentication() {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities());

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(authentication);
        when(userDetailsService.loadUserByUsername("juan@test.com")).thenReturn(userDetails);
        when(usuarioRepository.findByEmail("juan@test.com"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(loginRequestDTO))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Credenciales inválidas");

        verifyNoInteractions(jwtService);
    }

    @Test
    void login_ShouldNormalizeEmailBeforeAuthentication() {
        String mockToken = "mocked-jwt-token";
        loginRequestDTO.setEmail("  JUAN@TEST.COM  ");
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities());

        when(authenticationManager.authenticate(argThat(token ->
                "juan@test.com".equals(token.getPrincipal()))))
                .thenReturn(authentication);
        when(userDetailsService.loadUserByUsername("juan@test.com")).thenReturn(userDetails);
        when(jwtService.generarToken(userDetails)).thenReturn(mockToken);
        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));

        AuthResponseDTO response = authService.login(loginRequestDTO);

        assertEquals(mockToken, response.getToken());
        verify(usuarioRepository).findByEmail("juan@test.com");
        verify(userDetailsService).loadUserByUsername("juan@test.com");
    }

    // ==================== TESTS REGISTER ====================

    @Test
    void register_ShouldCreateUserAndClient_WhenValid() {
        // ✅ Configurar el cliente sin usuario asociado
        cliente.setUsuario(null);

        // ✅ Mock de las validaciones
        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");

        // ✅ Simular que clienteRepository.save() devuelve el cliente guardado con ID
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> {
            Cliente clienteGuardado = invocation.getArgument(0);
            // ✅ Asignar un ID al cliente guardado
            clienteGuardado.setIdCliente(1L);
            // ✅ El cliente guardado NO tiene usuario aún (esto es importante)
            return clienteGuardado;
        });

        // ✅ Simular que usuarioRepository.save() devuelve el usuario guardado
        // ✅ Y que el usuario tiene el cliente asociado
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuarioGuardado = invocation.getArgument(0);
            usuarioGuardado.setIdUsuario(1L);
            // ✅ El usuario tiene el cliente que se creó anteriormente
            Cliente clienteUsuario = usuarioGuardado.getCliente();
            if (clienteUsuario != null) {
                clienteUsuario.setUsuario(usuarioGuardado); // Relación bidireccional
                clienteUsuario.setIdCliente(1L);
            }
            return usuarioGuardado;
        });

        // ✅ Mock de la generación del token
        when(userDetailsService.loadUserByUsername("juan@test.com")).thenReturn(userDetails);
        when(jwtService.generarToken(userDetails)).thenReturn("jwt-token-mock");

        // ✅ Ejecutar
        AuthResponseDTO result = authService.register(registerRequestDTO);

        // ✅ Verificar
        assertThat(result).isNotNull();
        assertThat(result.getToken()).isEqualTo("jwt-token-mock");
        assertThat(result.getEmail()).isEqualTo("juan@test.com");
        assertThat(result.getRol()).isEqualTo("CLIENTE");
        assertThat(result.getIdCliente()).isEqualTo(1L);

        verify(usuarioRepository).existsByEmail("juan@test.com");
        verify(clienteRepository).save(any(Cliente.class));
        verify(usuarioRepository).save(argThat(u -> "Perez".equals(u.getApellido())));
        verify(jwtService).generarToken(any(UserDetails.class));
    }

    @Test
    void register_ShouldIgnoreClientSuppliedAdminRoleAndCreateCliente() {
        registerRequestDTO.setRol("ADMIN");
        registerRequestDTO.setEmail("admin@sintaxis.com");

        when(usuarioRepository.existsByEmail("admin@sintaxis.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("admin@sintaxis.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> {
            Cliente clienteGuardado = invocation.getArgument(0);
            clienteGuardado.setIdCliente(2L);
            return clienteGuardado;
        });
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuarioGuardado = invocation.getArgument(0);
            usuarioGuardado.setIdUsuario(2L);
            if (usuarioGuardado.getCliente() != null) {
                usuarioGuardado.getCliente().setIdCliente(2L);
            }
            return usuarioGuardado;
        });

        when(userDetailsService.loadUserByUsername("admin@sintaxis.com")).thenReturn(userDetails);
        when(jwtService.generarToken(userDetails)).thenReturn("jwt-token-admin");

        AuthResponseDTO result = authService.register(registerRequestDTO);

        assertThat(result).isNotNull();
        assertThat(result.getRol()).isEqualTo("CLIENTE");
        assertThat(result.getIdCliente()).isEqualTo(2L);
        verify(clienteRepository).save(any(Cliente.class));
        verify(usuarioRepository).save(argThat(u -> u.getRol() == Rol.CLIENTE));
    }

    @Test
    void register_ShouldIgnoreClientSuppliedEmpleadoRoleAndCreateCliente() {
        registerRequestDTO.setRol("EMPLEADO");
        registerRequestDTO.setEmail("empleado@sintaxis.com");

        when(usuarioRepository.existsByEmail("empleado@sintaxis.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("empleado@sintaxis.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> {
            Cliente clienteGuardado = invocation.getArgument(0);
            clienteGuardado.setIdCliente(3L);
            return clienteGuardado;
        });
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuarioGuardado = invocation.getArgument(0);
            usuarioGuardado.setIdUsuario(3L);
            return usuarioGuardado;
        });
        when(userDetailsService.loadUserByUsername("empleado@sintaxis.com")).thenReturn(userDetails);
        when(jwtService.generarToken(userDetails)).thenReturn("jwt-token-cliente");

        AuthResponseDTO result = authService.register(registerRequestDTO);

        assertThat(result.getRol()).isEqualTo("CLIENTE");
        verify(usuarioRepository).save(argThat(u -> u.getRol() == Rol.CLIENTE));
    }

    @Test
    void crearUsuarioAdmin_ShouldThrowException_WhenRolInvalid() {
        registerRequestDTO.setRol("INVALIDO");

        assertThatThrownBy(() -> authService.crearUsuarioAdmin(registerRequestDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Rol inválido");

        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void crearUsuarioAdmin_ShouldCreateStaffWithRequestedRole() {
        registerRequestDTO.setRol("ADMIN");
        registerRequestDTO.setEmail("staff@sintaxis.com");

        when(usuarioRepository.existsByEmail("staff@sintaxis.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("staff@sintaxis.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuarioGuardado = invocation.getArgument(0);
            usuarioGuardado.setIdUsuario(5L);
            return usuarioGuardado;
        });

        UsuarioResponseDTO result = authService.crearUsuarioAdmin(registerRequestDTO);

        assertThat(result.getIdUsuario()).isEqualTo(5L);
        assertThat(result.getRol()).isEqualTo("ADMIN");
        assertThat(result.getApellido()).isEqualTo("Perez");
        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void register_ShouldThrowException_WhenEmailAlreadyExistsAsUsuario() {
        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequestDTO))
                .isInstanceOf(EmailYaExistenteException.class)
                .hasMessageContaining("El email ya está registrado");

        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void register_ShouldTranslateDuplicateKeyRaceToEmailYaExistente() {
        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("juan@test.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(clienteRepository.save(any(Cliente.class)))
                .thenThrow(new DuplicateKeyException("email duplicado"));

        assertThatThrownBy(() -> authService.register(registerRequestDTO))
                .isInstanceOf(EmailYaExistenteException.class)
                .hasMessageContaining("El email ya está registrado");

        verify(usuarioRepository, never()).save(any(Usuario.class));
        verifyNoInteractions(jwtService);
    }

    @Test
    void register_ShouldThrowException_WhenEmailAlreadyExistsAsCliente() {
        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("juan@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequestDTO))
                .isInstanceOf(EmailYaExistenteException.class)
                .hasMessageContaining("El email ya está registrado");

        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void register_ShouldNormalizeEmailBeforeCheckingDuplicates() {
        registerRequestDTO.setEmail("  JUAN@TEST.COM  ");
        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequestDTO))
                .isInstanceOf(EmailYaExistenteException.class)
                .hasMessageContaining("El email ya está registrado");

        verify(usuarioRepository).existsByEmail("juan@test.com");
    }

    @Test
    void register_ShouldStoreNormalizedEmail_WhenValid() {
        registerRequestDTO.setEmail("  JUAN@TEST.COM  ");

        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("juan@test.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuarioGuardado = invocation.getArgument(0);
            usuarioGuardado.setIdUsuario(1L);
            return usuarioGuardado;
        });
        when(userDetailsService.loadUserByUsername("juan@test.com")).thenReturn(userDetails);
        when(jwtService.generarToken(userDetails)).thenReturn("jwt-token-mock");

        AuthResponseDTO result = authService.register(registerRequestDTO);

        assertThat(result.getEmail()).isEqualTo("juan@test.com");
        verify(clienteRepository).save(argThat(c -> "juan@test.com".equals(c.getEmail())));
        verify(usuarioRepository).save(argThat(u -> "juan@test.com".equals(u.getEmail())));
        verify(userDetailsService).loadUserByUsername("juan@test.com");
    }

    @Test
    void register_ShouldIgnoreIdClienteAndNeverReuseAnExistingProfile() {
        registerRequestDTO.setIdCliente(99L);
        cliente.setUsuario(usuario);

        when(usuarioRepository.existsByEmail("juan@test.com")).thenReturn(false);
        when(clienteRepository.existsByEmailIgnoreCase("juan@test.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encodedPassword");
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> {
            Cliente clienteGuardado = invocation.getArgument(0);
            clienteGuardado.setIdCliente(7L);
            return clienteGuardado;
        });
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuarioGuardado = invocation.getArgument(0);
            usuarioGuardado.setIdUsuario(7L);
            return usuarioGuardado;
        });
        when(userDetailsService.loadUserByUsername("juan@test.com")).thenReturn(userDetails);
        when(jwtService.generarToken(userDetails)).thenReturn("jwt-token-mock");

        AuthResponseDTO result = authService.register(registerRequestDTO);

        assertThat(result).isNotNull();
        assertThat(result.getIdCliente()).isEqualTo(7L);
        // El idCliente del navegador no se consulta ni se reutiliza.
        verify(clienteRepository, never()).findById(anyLong());
        verify(clienteRepository).save(any(Cliente.class));
        verify(usuarioRepository).save(any(Usuario.class));
    }

    // ==================== TESTS LOGOUT ====================

    @Test
    void logout_ShouldReturnSuccess_WhenTokenValid() {
        String authHeader = "Bearer valid-token";

        // ✅ Para métodos void, usamos doNothing() o simplemente no mockeamos
        doNothing().when(tokenBlacklistService).addToBlacklist("valid-token");

        LogoutResponseDTO result = authService.logout(authHeader);

        assertThat(result).isNotNull();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMensaje()).isEqualTo("Sesión cerrada exitosamente");

        verify(tokenBlacklistService).addToBlacklist("valid-token");
    }

    @Test
    void logout_ShouldThrowException_WhenAuthHeaderNull() {
        assertThatThrownBy(() -> authService.logout(null))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Token no válido");

        verify(tokenBlacklistService, never()).addToBlacklist(anyString());
    }

    @Test
    void logout_ShouldThrowException_WhenAuthHeaderInvalid() {
        String authHeader = "InvalidHeader";
        assertThatThrownBy(() -> authService.logout(authHeader))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Token no válido");

        verify(tokenBlacklistService, never()).addToBlacklist(anyString());
    }

    @Test
    void logout_ShouldThrowException_WhenTokenBlacklistFails() {
        String authHeader = "Bearer invalid-token";
        doThrow(new RuntimeException("Blacklist error")).when(tokenBlacklistService).addToBlacklist("invalid-token");

        // Un logout que no pudo revocar el token no puede responder 200.
        assertThatThrownBy(() -> authService.logout(authHeader))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Blacklist error");

        verify(tokenBlacklistService).addToBlacklist("invalid-token");
    }

    // ==================== TESTS CAMBIAR PASSWORD ====================

    @Test
    void cambiarPassword_ShouldUpdatePassword_WhenValid() {
        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("oldPassword", "encodedPassword")).thenReturn(true);
        when(passwordEncoder.encode("newPassword123")).thenReturn("newEncodedPassword");
        when(usuarioRepository.save(any(Usuario.class))).thenReturn(usuario);

        authService.cambiarPassword("juan@test.com", cambiarPasswordDTO);

        verify(usuarioRepository).findByEmail("juan@test.com");
        verify(passwordEncoder).matches("oldPassword", "encodedPassword");
        verify(passwordEncoder).encode("newPassword123");
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void cambiarPassword_ShouldThrowException_WhenUsuarioNotFound() {
        when(usuarioRepository.findByEmail("noexiste@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.cambiarPassword("noexiste@test.com", cambiarPasswordDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Usuario no encontrado");

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void cambiarPassword_ShouldThrowException_WhenPasswordIncorrect() {
        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("oldPassword", "encodedPassword")).thenReturn(false);

        assertThatThrownBy(() -> authService.cambiarPassword("juan@test.com", cambiarPasswordDTO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("La contraseña actual es incorrecta");

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    // ==================== TESTS PERFIL ====================

    @Test
    void perfil_ShouldReturnProfile_WhenUsuarioExists() {
        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));

        PerfilResponseDTO result = authService.perfil("juan@test.com");

        assertThat(result).isNotNull();
        assertThat(result.getIdUsuario()).isEqualTo(1L);
        assertThat(result.getNombre()).isEqualTo("Juan");
        assertThat(result.getEmail()).isEqualTo("juan@test.com");
        assertThat(result.getRol()).isEqualTo("CLIENTE");
        assertThat(result.getIdCliente()).isEqualTo(1L);
        assertThat(result.getNombreCliente()).isEqualTo("Juan");
        assertThat(result.getApellidoCliente()).isEqualTo("Perez");

        verify(usuarioRepository).findByEmail("juan@test.com");
    }

    @Test
    void perfil_ShouldReturnProfileWithoutClienteData_WhenUsuarioHasNoCliente() {
        usuario.setCliente(null);
        when(usuarioRepository.findByEmail("juan@test.com")).thenReturn(Optional.of(usuario));

        PerfilResponseDTO result = authService.perfil("juan@test.com");

        assertThat(result).isNotNull();
        assertThat(result.getIdUsuario()).isEqualTo(1L);
        assertThat(result.getIdCliente()).isNull();
        assertThat(result.getNombreCliente()).isNull();

        verify(usuarioRepository).findByEmail("juan@test.com");
    }

    @Test
    void perfil_ShouldThrowException_WhenUsuarioNotFound() {
        when(usuarioRepository.findByEmail("noexiste@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.perfil("noexiste@test.com"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Usuario no encontrado");
    }

    // ==================== TESTS ASOCIAR CLIENTE ====================

    @Test
    void asociarCliente_ShouldAssociateClient_WhenValid() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(cliente));
        when(usuarioRepository.save(any(Usuario.class))).thenReturn(usuario);

        authService.asociarCliente(1L, 1L);

        assertThat(usuario.getCliente()).isEqualTo(cliente);
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void asociarCliente_ShouldThrowException_WhenUsuarioNotFound() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.asociarCliente(99L, 1L))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Usuario no encontrado con id: 99");

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void asociarCliente_ShouldThrowException_WhenClienteNotFound() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(clienteRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.asociarCliente(1L, 99L))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Cliente no encontrado con id: 99");

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    // ==================== TESTS CLIENTES SIN USUARIO ====================
    @Test
    void clientesSinUsuario_ShouldReturnClientsWithoutUser() {
        // ✅ El primer cliente TIENE usuario asociado
        cliente.setUsuario(usuario);  // ← Importante: este cliente NO debe aparecer en el resultado

        // ✅ El segundo cliente NO tiene usuario asociado
        Cliente cliente2 = new Cliente();
        cliente2.setIdCliente(2L);
        cliente2.setNombre("Maria");
        cliente2.setApellido("Lopez");
        cliente2.setEmail("maria@test.com");
        cliente2.setUsuario(null);  // ← Este SÍ debe aparecer

        when(clienteRepository.findAll()).thenReturn(Arrays.asList(cliente, cliente2));

        List<ClienteResponseDTO> result = authService.clientesSinUsuario();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getIdCliente()).isEqualTo(2L);
        assertThat(result.get(0).getNombre()).isEqualTo("Maria");

        verify(clienteRepository).findAll();
    }

    @Test
    void clientesSinUsuario_ShouldReturnEmpty_WhenAllClientsHaveUser() {
        cliente.setUsuario(usuario);
        when(clienteRepository.findAll()).thenReturn(Arrays.asList(cliente));

        List<ClienteResponseDTO> result = authService.clientesSinUsuario();

        assertThat(result).isEmpty();
        verify(clienteRepository).findAll();
    }

    @Test
    void clientesSinUsuario_ShouldReturnEmpty_WhenNoClients() {
        when(clienteRepository.findAll()).thenReturn(List.of());

        List<ClienteResponseDTO> result = authService.clientesSinUsuario();

        assertThat(result).isEmpty();
        verify(clienteRepository).findAll();
    }

    // ==================== TESTS LISTAR USUARIOS ====================

    @Test
    void listarUsuarios_ShouldReturnUsersInDescendingIdOrder() {
        Usuario usuario1 = new Usuario();
        usuario1.setIdUsuario(1L);
        usuario1.setNombre("Usuario Viejo");
        usuario1.setApellido("Viejo");
        usuario1.setEmail("viejo@test.com");
        usuario1.setRol(Rol.CLIENTE);
        usuario1.setActivo(true);

        Usuario usuario2 = new Usuario();
        usuario2.setIdUsuario(2L);
        usuario2.setNombre("Usuario Nuevo");
        usuario2.setApellido("Nuevo");
        usuario2.setEmail("nuevo@test.com");
        usuario2.setRol(Rol.EMPLEADO);
        usuario2.setActivo(true);

        when(usuarioRepository.findAllByOrderByIdUsuarioDesc())
                .thenReturn(Arrays.asList(usuario2, usuario1));

        List<UsuarioResponseDTO> result = authService.listarUsuarios();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getIdUsuario()).isEqualTo(2L);
        assertThat(result.get(0).getEmail()).isEqualTo("nuevo@test.com");
        assertThat(result.get(0).getApellido()).isEqualTo("Nuevo");
        assertThat(result.get(1).getIdUsuario()).isEqualTo(1L);
        assertThat(result.get(1).getEmail()).isEqualTo("viejo@test.com");
        assertThat(result.get(1).getApellido()).isEqualTo("Viejo");
        verify(usuarioRepository).findAllByOrderByIdUsuarioDesc();
    }

    // ==================== TESTS ACTUALIZAR USUARIO ====================

    @Test
    void actualizarUsuario_ShouldRejectEmailOfAnotherUser() {
        Usuario otro = crearUsuario(2L, "otro@test.com", Rol.CLIENTE);
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "  OTRO@TEST.COM ", "CLIENTE", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByEmail("otro@test.com")).thenReturn(Optional.of(otro));

        assertThatThrownBy(() -> authService.actualizarUsuario(1L, dto))
                .isInstanceOf(EmailYaExistenteException.class)
                .hasMessageContaining("Ya existe otro usuario con ese email");

        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void actualizarUsuario_ShouldRejectEmailOfAnotherClientProfile() {
        Cliente otroCliente = new Cliente();
        otroCliente.setIdCliente(2L);
        otroCliente.setEmail("cliente.otro@test.com");
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "cliente.otro@test.com", "CLIENTE", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByEmail("cliente.otro@test.com")).thenReturn(Optional.empty());
        when(clienteRepository.findFirstByEmailIgnoreCaseOrderByActivoDescIdClienteDesc("cliente.otro@test.com"))
                .thenReturn(Optional.of(otroCliente));

        assertThatThrownBy(() -> authService.actualizarUsuario(1L, dto))
                .isInstanceOf(EmailYaExistenteException.class)
                .hasMessageContaining("Ya existe un cliente con ese email");

        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(clienteRepository, never()).save(any(Cliente.class));
    }

    @Test
    void actualizarUsuario_ShouldAllowSameEmailWithDifferentCaseAndNormalizeIt() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan Actualizado", "  JUAN@TEST.COM  ", "CLIENTE", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UsuarioResponseDTO result = authService.actualizarUsuario(1L, dto);

        assertThat(result.getEmail()).isEqualTo("juan@test.com");
        assertThat(result.getNombre()).isEqualTo("Juan Actualizado");
        verify(usuarioRepository).save(argThat(u -> "juan@test.com".equals(u.getEmail())));
    }

    @Test
    void actualizarUsuario_ShouldSyncAssociatedClientEmailWhenUserEmailChanges() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "nuevo@test.com", "CLIENTE", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByEmail("nuevo@test.com")).thenReturn(Optional.empty());
        when(clienteRepository.findFirstByEmailIgnoreCaseOrderByActivoDescIdClienteDesc("nuevo@test.com"))
                .thenReturn(Optional.of(cliente));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UsuarioResponseDTO result = authService.actualizarUsuario(1L, dto);

        assertThat(result.getEmail()).isEqualTo("nuevo@test.com");
        assertThat(cliente.getEmail()).isEqualTo("nuevo@test.com");
        verify(clienteRepository).save(cliente);
    }

    @Test
    void actualizarUsuario_ShouldRejectRoleChangeWithoutAdminAuthentication() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "juan@test.com", "EMPLEADO", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> authService.actualizarUsuario(1L, dto))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Solo un administrador puede cambiar el rol");

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void actualizarUsuario_ShouldAllowRoleChangeForAdmin() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin@test.com", null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "juan@test.com", "EMPLEADO", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UsuarioResponseDTO result = authService.actualizarUsuario(1L, dto);

        assertThat(result.getRol()).isEqualTo("EMPLEADO");
        verify(usuarioRepository).save(argThat(u -> u.getRol() == Rol.EMPLEADO));
    }

    @Test
    void actualizarUsuario_ShouldUpdateApellido() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "juan@test.com", "CLIENTE", true);
        dto.setApellido("Pérez Actualizado");

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UsuarioResponseDTO result = authService.actualizarUsuario(1L, dto);

        assertThat(result.getApellido()).isEqualTo("Pérez Actualizado");
        verify(usuarioRepository).save(argThat(u -> "Pérez Actualizado".equals(u.getApellido())));
    }

    @Test
    void actualizarUsuario_ShouldSyncContactFieldsToAssociatedClient() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "juan@test.com", "CLIENTE", true);
        dto.setApellido("Perez");
        dto.setTelefono("999888777");
        dto.setDireccion("Nueva Direccion 456");

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UsuarioResponseDTO result = authService.actualizarUsuario(1L, dto);

        assertThat(cliente.getTelefono()).isEqualTo("999888777");
        assertThat(cliente.getDireccion()).isEqualTo("Nueva Direccion 456");
        assertThat(result.getTelefono()).isEqualTo("999888777");
        assertThat(result.getDireccion()).isEqualTo("Nueva Direccion 456");
        assertThat(result.getIdCliente()).isEqualTo(1L);
        verify(clienteRepository).save(cliente);
    }

    @Test
    void actualizarUsuario_ShouldPreserveContactFieldsWhenNotProvided() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "juan@test.com", "CLIENTE", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(clienteRepository.save(any(Cliente.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.actualizarUsuario(1L, dto);

        assertThat(cliente.getTelefono()).isEqualTo("123456789");
        assertThat(cliente.getDireccion()).isEqualTo("Calle Falsa 123");
    }

    @Test
    void actualizarUsuario_ShouldRejectInvalidRole() {
        UsuarioUpdateDTO dto = crearUpdateDTO("Juan", "juan@test.com", "SUPERADMIN", true);

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> authService.actualizarUsuario(1L, dto))
                .isInstanceOf(RolInvalidoException.class)
                .hasMessageContaining("Rol inválido");

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    private Usuario crearUsuario(Long id, String email, Rol rol) {
        Usuario nuevo = new Usuario();
        nuevo.setIdUsuario(id);
        nuevo.setNombre("Otro");
        nuevo.setEmail(email);
        nuevo.setRol(rol);
        nuevo.setActivo(true);
        return nuevo;
    }

    private UsuarioUpdateDTO crearUpdateDTO(String nombre, String email, String rol, boolean activo) {
        UsuarioUpdateDTO dto = new UsuarioUpdateDTO();
        dto.setNombre(nombre);
        dto.setEmail(email);
        dto.setRol(rol);
        dto.setActivo(activo);
        return dto;
    }
}