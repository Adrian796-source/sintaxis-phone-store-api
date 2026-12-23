package com.adrian.sintaxis.security;

import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regresión de seguridad con infraestructura REAL: JwtService, TokenBlacklistService,
 * UserDetailsServiceImpl, BCrypt y H2. No se mockean ni la clave JWT ni el flujo
 * de autenticación. Demuestra que los ataques del hallazgo P0 fallan.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthSecurityIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
    private static final String AUTHORIZATION = "Authorization";

    // Token de 64 caracteres hexadecimales válido (formato correcto) usado como
    // valor "correcto" de prueba. Nunca se persiste en claro: el servicio guarda
    // su hash SHA-256 en Base64.
    private static final String TOKEN_CORRECTO = "ab".repeat(32);
    // Token de 64 caracteres hexadecimales válido pero incorrecto.
    private static final String TOKEN_INVALIDO = "00".repeat(32);
    private static final String CODIGO_RECUPERACION_GENERICO = "Código de recuperación inválido o expirado";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private org.springframework.security.core.userdetails.UserDetailsService userDetailsService;

    @Test
    void logout_revokesTokenUsingTheSameKeyDerivationAsJwtService() throws Exception {
        String email = "logout.real@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        String token = login(email, PASSWORD);

        mockMvc.perform(get("/api/auth/perfil").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        // Antes del fix, addToBlacklist fallaba con DecodingException y el token
        // seguía siendo aceptado durante 24 horas.
        mockMvc.perform(get("/api/auth/perfil").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivatedUser_cannotLoginNorKeepUsingAnExistingToken() throws Exception {
        String email = "disabled.real@sintaxis.test";
        crearUsuario(email, Rol.EMPLEADO, true);

        String token = login(email, PASSWORD);

        Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow();
        usuario.setActivo(false);
        usuarioRepository.saveAndFlush(usuario);

        mockMvc.perform(get("/api/auth/perfil").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void passwordChange_invalidatesOldPasswordAndPreviouslyIssuedTokens() throws Exception {
        String email = "change.real@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        String token = login(email, PASSWORD);

        mockMvc.perform(patch("/api/auth/cambiar-password")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "passwordActual", PASSWORD,
                                "passwordNueva", "nuevaPassword123"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/perfil").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, PASSWORD)))
                .andExpect(status().isUnauthorized());

        login(email, "nuevaPassword123");
    }

    @Test
    void resetCode_isStoredHashedAndBlockedAfterFiveWrongAttempts() throws Exception {
        String email = "reset.attempts@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        asignarTokenReset(email, TOKEN_CORRECTO);

        Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(usuario.getResetToken())
                .isNotBlank()
                .hasSize(44)
                .isNotEqualTo(TOKEN_CORRECTO)
                .isEqualTo(hashToken(TOKEN_CORRECTO));

        for (int intento = 0; intento < 5; intento++) {
            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(resetJson(email, TOKEN_INVALIDO, "nuevaPassword123")))
                    .andExpect(status().isBadRequest());
        }

        // El código correcto ya no sirve: el token fue invalidado por fuerza bruta.
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, TOKEN_CORRECTO, "nuevaPassword123")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resetWithValidCode_changesPasswordAndRevokesSessions() throws Exception {
        String email = "reset.success@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        String tokenViejo = login(email, PASSWORD);

        asignarTokenReset(email, TOKEN_CORRECTO);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, TOKEN_CORRECTO, "nuevaPassword123")))
                .andExpect(status().isNoContent());

        Usuario trasReset = usuarioRepository.findByEmail(email).orElse(null);
        assertThat(trasReset).as("El usuario debe seguir existiendo tras el reset").isNotNull();
        assertThat(passwordEncoder.matches("nuevaPassword123", trasReset.getPassword())).isTrue();
        assertThat(usuarioRepository.findByEmail(email)).isPresent();
        assertThat(jwtService.esTokenValido(
                tokenViejo, userDetailsService.loadUserByUsername(email)))
                .as("El token previo al cambio de contraseña debe quedar revocado")
                .isFalse();

        mockMvc.perform(get("/api/auth/perfil").header(AUTHORIZATION, "Bearer " + tokenViejo))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, PASSWORD)))
                .andExpect(status().isUnauthorized());

        login(email, "nuevaPassword123");
    }

    @Test
    void login_unknownEmailAndWrongPasswordReturnTheSameGenericError() throws Exception {
        String email = "enum.real@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        String missingUserError = loginError("no.existe@sintaxis.test", PASSWORD);
        String wrongPasswordError = loginError(email, "password-incorrecta");

        assertThat(missingUserError)
                .as("El email inexistente no debe producir un mensaje distinto")
                .isEqualTo(wrongPasswordError)
                .isEqualTo("Credenciales inválidas");
    }

    @Test
    void resetPassword_doesNotRevealWhetherEmailExists() throws Exception {
        String emailExistente = "enum.reset.existe@sintaxis.test";
        crearUsuario(emailExistente, Rol.CLIENTE, true);
        asignarTokenReset(emailExistente, TOKEN_CORRECTO);

        String errorInexistente = resetError("enum.reset.noexiste@sintaxis.test", TOKEN_INVALIDO);
        String errorIncorrecto = resetError(emailExistente, TOKEN_INVALIDO);

        assertThat(errorInexistente)
                .as("El email inexistente y el código incorrecto deben devolver el mismo error")
                .isEqualTo(errorIncorrecto)
                .isEqualTo(CODIGO_RECUPERACION_GENERICO);

        // Cuatro intentos fallidos adicionales llevan al bloqueo por fuerza bruta;
        // el mensaje debe seguir siendo idéntico (antes filtraba 'bloqueado').
        String errorBloqueado = null;
        for (int intento = 0; intento < 4; intento++) {
            errorBloqueado = resetError(emailExistente, TOKEN_INVALIDO);
        }
        assertThat(errorBloqueado)
                .as("El bloqueo por intentos no debe revelar que la cuenta existe")
                .isEqualTo(CODIGO_RECUPERACION_GENERICO);
    }

    @Test
    void forgotPassword_returns204UniformlyAndStoresTokenAsHash() throws Exception {
        String emailExistente = "forgot.hash@sintaxis.test";
        crearUsuario(emailExistente, Rol.CLIENTE, true);

        // Respuesta idéntica (204 sin body) exista o no la cuenta.
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", emailExistente))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "no.existe@sintaxis.test"))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        Usuario usuario = usuarioRepository.findByEmail(emailExistente).orElseThrow();
        assertThat(usuario.getResetToken())
                .as("El token debe persistirse como hash SHA-256 en Base64 (44 caracteres)")
                .isNotBlank()
                .hasSize(44)
                .matches("^[A-Za-z0-9+/]{43}=$");
        assertThat(usuario.getResetTokenAttempts()).isZero();
    }

    @Test
    void resetPassword_expiredToken_returns400Generic() throws Exception {
        String email = "reset.expired@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow();
        usuario.setResetToken(hashToken(TOKEN_CORRECTO));
        usuario.setResetTokenAttempts(0);
        usuario.setResetTokenExpiry(
                LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")).minusMinutes(1));
        usuarioRepository.saveAndFlush(usuario);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, TOKEN_CORRECTO, "nuevaPassword123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(CODIGO_RECUPERACION_GENERICO));
    }

    @Test
    void resetPassword_malformedToken_returns400Generic() throws Exception {
        String email = "reset.format@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        // Longitud incorrecta (6 caracteres) → 400 de validación, sin filtrar si
        // el email existe.
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, "123456", "nuevaPassword123")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cambiarPassword_rejectsWeakPasswords() throws Exception {
        String email = "change.weak@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        String token = login(email, PASSWORD);

        // Sin complejidad (8 caracteres todo en minúsculas): 400.
        mockMvc.perform(patch("/api/auth/cambiar-password")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "passwordActual", PASSWORD,
                                "passwordNueva", "abcdefgh"))))
                .andExpect(status().isBadRequest());

        // Menor a 8 caracteres: 400.
        mockMvc.perform(patch("/api/auth/cambiar-password")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "passwordActual", PASSWORD,
                                "passwordNueva", "Abc1"))))
                .andExpect(status().isBadRequest());

        // Contraseña válida: 204.
        mockMvc.perform(patch("/api/auth/cambiar-password")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "passwordActual", PASSWORD,
                                "passwordNueva", "NuevaClave123"))))
                .andExpect(status().isNoContent());
    }

    @Test
    void resetPassword_rejectsWeakPassword() throws Exception {
        String email = "reset.weak@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        asignarTokenReset(email, TOKEN_CORRECTO);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, TOKEN_CORRECTO, "abcdefgh")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicRegistration_ignoresEmpleadoRoleAndIssuedTokenHasNoAdminAccess() throws Exception {
        String email = "empleado.escalada@sintaxis.test";

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Atacante",
                                "apellido", "Empleado",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "EMPLEADO"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andReturn();

        Usuario creado = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(creado.getRol()).isEqualTo(Rol.CLIENTE);

        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();

        // El rol no puede escalarse ni siquiera manipulando el payload: el JWT
        // emitido sigue siendo de CLIENTE y no accede a endpoints de ADMIN.
        mockMvc.perform(get("/api/auth/usuarios").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCannotChangeAUsersEmailToAnotherUsersEmail() throws Exception {
        String primerEmail = "email.duplicado.a@sintaxis.test";
        String segundoEmail = "email.duplicado.b@sintaxis.test";
        crearUsuario(primerEmail, Rol.CLIENTE, true);
        crearUsuario(segundoEmail, Rol.CLIENTE, true);

        Usuario segundo = usuarioRepository.findByEmail(segundoEmail).orElseThrow();

        mockMvc.perform(put("/api/auth/usuarios/{id}", segundo.getIdUsuario())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Segundo",
                                "email", primerEmail,
                                "rol", "CLIENTE",
                                "activo", true))))
                .andExpect(status().isConflict());

        Usuario recargado = usuarioRepository.findById(segundo.getIdUsuario()).orElseThrow();
        assertThat(recargado.getEmail()).isEqualTo(segundoEmail);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void userApiExposesApellido() throws Exception {
        String email = "apellido.api@sintaxis.test";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana",
                                "apellido", "Gómez",
                                "email", email,
                                "password", PASSWORD))))
                .andExpect(status().isCreated());

        Usuario creado = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(creado.getApellido()).isEqualTo("Gómez");

        mockMvc.perform(get("/api/auth/usuarios/{id}", creado.getIdUsuario()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apellido").value("Gómez"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCreateUserPersistsApellidoForEveryRole() throws Exception {
        String[][] casos = {
                {"CLIENTE", "Gómez"},
                {"EMPLEADO", "Rodríguez"},
                {"ADMIN", "Fernández"}
        };

        for (String[] caso : casos) {
            String rol = caso[0];
            String apellido = caso[1];
            String email = "alta.apellido." + rol.toLowerCase() + "@sintaxis.test";

            mockMvc.perform(post("/api/auth/usuarios")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "nombre", "Ana",
                                    "apellido", apellido,
                                    "email", email,
                                    "password", PASSWORD,
                                    "rol", rol))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.apellido").value(apellido))
                    .andExpect(jsonPath("$.rol").value(rol));

            Usuario creado = usuarioRepository.findByEmail(email).orElseThrow();
            assertThat(creado.getApellido())
                    .as("El apellido debe persistirse al crear un usuario %s", rol)
                    .isEqualTo(apellido);

            if ("CLIENTE".equals(rol)) {
                assertThat(creado.getCliente()).isNotNull();
                assertThat(creado.getCliente().getApellido())
                        .as("El perfil comercial del cliente también debe conservar el apellido")
                        .isEqualTo(apellido);
            }
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminUpdateUserPersistsApellidoInUserAndClientProfile() throws Exception {
        String email = "edicion.apellido@sintaxis.test";

        mockMvc.perform(post("/api/auth/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana",
                                "apellido", "Original",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated());

        Usuario creado = usuarioRepository.findByEmail(email).orElseThrow();

        mockMvc.perform(put("/api/auth/usuarios/{id}", creado.getIdUsuario())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana",
                                "apellido", "Actualizado",
                                "email", email,
                                "rol", "CLIENTE",
                                "activo", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apellido").value("Actualizado"));

        Usuario actualizado = usuarioRepository.findById(creado.getIdUsuario()).orElseThrow();
        assertThat(actualizado.getApellido()).isEqualTo("Actualizado");
        assertThat(actualizado.getCliente()).isNotNull();
        assertThat(actualizado.getCliente().getApellido()).isEqualTo("Actualizado");
    }

    private String loginError(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isUnauthorized())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("error").asText();
    }

    private String resetError(String email, String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, token, "ClaveNueva123")))
                .andExpect(status().isBadRequest())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("error").asText();
    }

    private void crearUsuario(String email, Rol rol, boolean activo) {
        Usuario usuario = new Usuario();
        usuario.setNombre("Usuario Seguridad");
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(PASSWORD));
        usuario.setRol(rol);
        usuario.setActivo(activo);
        usuarioRepository.saveAndFlush(usuario);
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    /**
     * Replica el hash SHA-256 + Base64 que {@code AuthService} aplica al token de
     * recuperación, para poder fijar en la BD un token conocido sin depender del
     * log (que ya no escribe el token en claro).
     */
    private String hashToken(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private void asignarTokenReset(String email, String rawToken) {
        Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow();
        usuario.setResetToken(hashToken(rawToken));
        usuario.setResetTokenAttempts(0);
        usuario.setResetTokenExpiry(
                LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")).plusMinutes(10));
        usuarioRepository.saveAndFlush(usuario);
    }

    private String loginJson(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(Map.of("email", email, "password", password));
    }

    private String resetJson(String email, String token, String passwordNueva) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "email", email,
                "token", token,
                "passwordNueva", passwordNueva));
    }
}
