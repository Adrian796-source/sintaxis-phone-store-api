package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.*;
import com.adrian.sintaxis.security.AuthRateLimitService;
import com.adrian.sintaxis.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Autenticación", description = "Registro, login, perfil y cambio de contraseña")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimitService authRateLimitService;

    @Operation(summary = "Registrar cliente", description = "Registro público. Siempre crea un usuario con rol CLIENTE y un cliente nuevo; "
            + "cualquier rol o idCliente enviado por el navegador se ignora.")
    @PostMapping("/register")
    public ResponseEntity<AuthResponseDTO> register(@Valid @RequestBody RegisterRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(dto));
    }

    @Operation(summary = "Crear usuario (ADMIN)", description = "Crea un usuario de backoffice con el rol indicado (ADMIN, EMPLEADO o CLIENTE). "
            + "Requiere rol ADMIN. Es el único camino permitido para crear staff.")
    @PostMapping("/usuarios")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UsuarioResponseDTO> crearUsuarioAdmin(@Valid @RequestBody RegisterRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.crearUsuarioAdmin(dto));
    }

    @Operation(summary = "Listar usuarios", description = "Lista todos los usuarios del sistema. Requiere rol ADMIN.")
    @GetMapping("/usuarios")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UsuarioResponseDTO>> listarUsuarios() {
        return ResponseEntity.ok(authService.listarUsuarios());
    }

    @Operation(summary = "Obtener usuario por ID", description = "Obtiene los detalles de un usuario específico por su ID. Requiere rol ADMIN.")
    @GetMapping("/usuarios/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UsuarioResponseDTO> obtenerUsuarioPorId(@PathVariable Long id) {
        return ResponseEntity.ok(authService.obtenerUsuarioPorId(id));
    }

    @Operation(summary = "Actualizar usuario", description = "Actualiza los datos de un usuario existente (nombre, email, rol, estado, contraseña opcional). "
            + "Permitido a ADMIN/EMPLEADO o al propio usuario; solo ADMIN puede cambiar rol o estado activo.")
    @PutMapping("/usuarios/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
    public ResponseEntity<UsuarioResponseDTO> actualizarUsuario(@PathVariable Long id, @Valid @RequestBody UsuarioUpdateDTO dto) {
        return ResponseEntity.ok(authService.actualizarUsuario(id, dto));
    }

    @Operation(summary = "Actualizar usuario (parcial)", description = "Alias PATCH de la actualización de usuario. "
            + "Permitido a ADMIN/EMPLEADO o al propio usuario; solo ADMIN puede cambiar rol o estado activo.")
    @PatchMapping("/usuarios/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
    public ResponseEntity<UsuarioResponseDTO> actualizarUsuarioParcial(@PathVariable Long id, @Valid @RequestBody UsuarioUpdateDTO dto) {
        return ResponseEntity.ok(authService.actualizarUsuario(id, dto));
    }

    @Operation(summary = "Eliminar usuario", description = "Elimina lógicamente o desactiva/elimina un usuario del sistema. Requiere rol ADMIN.")
    @DeleteMapping("/usuarios/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> eliminarUsuario(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        authService.eliminarUsuario(id, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Login", description = "Autentica al usuario y devuelve un token JWT para usar en los endpoints protegidos. "
            + "Limitado por IP (por defecto 10 peticiones por minuto); al excederlo responde 429 con Retry-After.")
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody LoginRequestDTO dto,
                                                 HttpServletRequest request) {
        authRateLimitService.checkLogin(request.getRemoteAddr());
        return ResponseEntity.ok(authService.login(dto));
    }

    @Operation(summary = "Ver perfil", description = "Devuelve los datos del usuario autenticado. Si tiene un cliente vinculado también muestra sus datos, puntos y si es VIP.")
    @GetMapping("/perfil")
    public ResponseEntity<PerfilResponseDTO> perfil(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(authService.perfil(userDetails.getUsername()));
    }

    @Operation(summary = "Cambiar contraseña", description = "Permite al usuario autenticado cambiar su contraseña. Requiere ingresar la contraseña actual.")
    @PatchMapping("/cambiar-password")
    public ResponseEntity<Void> cambiarPassword(@AuthenticationPrincipal UserDetails userDetails,
                                                @Valid @RequestBody CambiarPasswordDTO dto) {
        authService.cambiarPassword(userDetails.getUsername(), dto);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Solicitar recuperación de contraseña", description = "Genera un token temporal de recuperación enviado (simulado en logs del servidor) para restablecer la contraseña. "
            + "Limitado por email (por defecto 3 peticiones por hora) además del cooldown de 60 segundos; al excederlo responde 429 con Retry-After.")
    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequestDTO dto) {
        authRateLimitService.checkForgotPassword(dto.getEmail());
        authService.forgotPassword(dto);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Restablecer contraseña", description = "Restablece la contraseña utilizando el token temporal recibido.")
    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordDTO dto) {
        authService.resetPassword(dto);
        return ResponseEntity.noContent().build();
    }

    // ==================== ASOCIACIÓN CLIENTE ====================

    @Operation(summary = "Asociar cliente a usuario",
            description = "Asigna un cliente existente a un usuario. Requiere rol ADMIN.")
    @PatchMapping("/usuarios/{idUsuario}/asociar-cliente")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> asociarCliente(
            @PathVariable Long idUsuario,
            @RequestBody AsociarClienteDTO dto) {

        authService.asociarCliente(idUsuario, dto.getIdCliente());
        return ResponseEntity.ok("Cliente asociado correctamente al usuario");
    }

    @Operation(summary = "Ver clientes sin usuario",
            description = "Lista todos los clientes que no tienen un usuario asociado. Requiere rol ADMIN.")
    @GetMapping("/clientes-sin-usuario")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ClienteResponseDTO>> clientesSinUsuario() {
        return ResponseEntity.ok(authService.clientesSinUsuario());
    }

    @PostMapping("/logout")
    @Operation(
            summary = "Cerrar sesión",
            description = "Invalida el token JWT actual agregándolo a la blacklist. El token no podrá ser utilizado nuevamente.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    public ResponseEntity<LogoutResponseDTO> logout(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        LogoutResponseDTO response = authService.logout(authHeader);
        return ResponseEntity.ok(response);
    }
}


