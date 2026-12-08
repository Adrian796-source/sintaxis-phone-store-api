package com.adrian.sintaxis.security;

import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regresión de seguridad con infraestructura REAL: JwtService, TokenBlacklistService,
 * UserDetailsServiceImpl, BCrypt y H2. No se mockean ni la clave JWT ni el flujo
 * de autenticación. Demuestra que los ataques del hallazgo P0 fallan.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AuthSecurityIntegrationTest {

    private static final String PASSWORD = "password123";
    private static final String AUTHORIZATION = "Authorization";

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
    void resetCode_isStoredHashedAndBlockedAfterFiveWrongAttempts(CapturedOutput output) throws Exception {
        String email = "reset.attempts@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        solicitarCodigo(email);
        String codigo = extraerUltimoCodigo(output, email);

        Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(usuario.getResetToken())
                .isNotBlank()
                .hasSize(44)
                .isNotEqualTo(codigo);

        for (int intento = 0; intento < 5; intento++) {
            mockMvc.perform(post("/api/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(resetJson(email, "000000", "nuevaPassword123")))
                    .andExpect(status().isUnauthorized());
        }

        // El código correcto ya no sirve: el token fue invalidado por fuerza bruta.
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, codigo, "nuevaPassword123")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resetWithValidCode_changesPasswordAndRevokesSessions(CapturedOutput output) throws Exception {
        String email = "reset.success@sintaxis.test";
        crearUsuario(email, Rol.CLIENTE, true);

        String tokenViejo = login(email, PASSWORD);

        solicitarCodigo(email);
        String codigo = extraerUltimoCodigo(output, email);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetJson(email, codigo, "nuevaPassword123")))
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

    private void solicitarCodigo(String email) throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isNoContent());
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

    private String extraerUltimoCodigo(CapturedOutput output, String email) {
        Matcher matcher = Pattern.compile(
                        Pattern.quote(email) + ": (\\d{6})")
                .matcher(output.getOut());
        String codigo = null;
        while (matcher.find()) {
            codigo = matcher.group(1);
        }
        assertThat(codigo).as("El OTP debe aparecer en el log de test").isNotNull();
        return codigo;
    }
}
