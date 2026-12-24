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
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Seguridad de propiedad sobre la actualización de usuarios con infraestructura
 * real (H2 + JWT + BCrypt + filtros de Spring Security), sin mocks. Un CLIENTE
 * solo puede editar su propia cuenta, nunca la de otro CLIENTE; ADMIN y
 * EMPLEADO pueden editar cualquier cuenta, pero solo ADMIN cambia rol/estado.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OwnershipSecurityIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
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
    private UserDetailsService userDetailsService;

    @Test
    void clienteNoPuedeModificarUsuarioAjenoPeroSiPuedeModificarseASiMismo() throws Exception {
        String emailA = "owner.a." + System.nanoTime() + "@sintaxis.test";
        String emailB = "owner.b." + System.nanoTime() + "@sintaxis.test";
        ClienteHttp clienteA = registrarCliente(emailA);
        ClienteHttp clienteB = registrarCliente(emailB);

        // CLIENTE A intenta modificar el perfil de CLIENTE B (PUT y PATCH): 403.
        mockMvc.perform(patch("/api/auth/usuarios/{id}", clienteB.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + clienteA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Hackeado", emailB, "CLIENTE", true)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/auth/usuarios/{id}", clienteB.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + clienteA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Hackeado", emailB, "CLIENTE", true)))
                .andExpect(status().isForbidden());

        Usuario bSinCambios = usuarioRepository.findById(clienteB.idUsuario()).orElseThrow();
        assertThat(bSinCambios.getNombre()).isEqualTo("Cliente");

        // CLIENTE A no puede escalar su propio rol ni desactivarse/activarse.
        mockMvc.perform(patch("/api/auth/usuarios/{id}", clienteA.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + clienteA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Cliente A", emailA, "ADMIN", true)))
                .andExpect(status().isForbidden());

        // CLIENTE A puede modificar sus propios datos permitidos.
        mockMvc.perform(patch("/api/auth/usuarios/{id}", clienteA.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + clienteA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Cliente A Editado", emailA, "CLIENTE", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Cliente A Editado"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"));

        Usuario aActualizado = usuarioRepository.findById(clienteA.idUsuario()).orElseThrow();
        assertThat(aActualizado.getNombre()).isEqualTo("Cliente A Editado");
        assertThat(aActualizado.getRol()).isEqualTo(Rol.CLIENTE);
    }

    @Test
    void adminYEmpleadoPuedenModificarCualquierUsuarioYAdminControlaRolEstado() throws Exception {
        String emailCliente = "owner.target." + System.nanoTime() + "@sintaxis.test";
        String emailAdmin = "owner.admin." + System.nanoTime() + "@sintaxis.test";
        String emailEmpleado = "owner.empleado." + System.nanoTime() + "@sintaxis.test";
        ClienteHttp cliente = registrarCliente(emailCliente);
        String adminToken = crearStaffYToken(emailAdmin, Rol.ADMIN);
        String empleadoToken = crearStaffYToken(emailEmpleado, Rol.EMPLEADO);

        // EMPLEADO puede editar datos de otro usuario, pero no cambiar rol/estado.
        mockMvc.perform(patch("/api/auth/usuarios/{id}", cliente.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + empleadoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Editado por Empleado", emailCliente, "CLIENTE", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Editado por Empleado"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"));

        mockMvc.perform(patch("/api/auth/usuarios/{id}", cliente.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + empleadoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Escalada", emailCliente, "ADMIN", true)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/auth/usuarios/{id}", cliente.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + empleadoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Desactivar", emailCliente, "CLIENTE", false)))
                .andExpect(status().isForbidden());

        // ADMIN puede editar a otro usuario, incluyendo rol y estado activo.
        mockMvc.perform(put("/api/auth/usuarios/{id}", cliente.idUsuario())
                        .header(AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUsuario("Editado por Admin", emailCliente, "EMPLEADO", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Editado por Admin"))
                .andExpect(jsonPath("$.rol").value("EMPLEADO"));

        Usuario finalTarget = usuarioRepository.findById(cliente.idUsuario()).orElseThrow();
        assertThat(finalTarget.getRol()).isEqualTo(Rol.EMPLEADO);
        assertThat(finalTarget.isActivo()).isTrue();
    }

    private record ClienteHttp(String email, String token, Long idUsuario) {
    }

    private ClienteHttp registrarCliente(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Cliente",
                                "apellido", "Prueba",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated())
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
        Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow();
        return new ClienteHttp(email, token, usuario.getIdUsuario());
    }

    private String crearStaffYToken(String email, Rol rol) {
        Usuario staff = new Usuario();
        staff.setNombre("Staff");
        staff.setApellido("Prueba");
        staff.setEmail(email);
        staff.setPassword(passwordEncoder.encode(PASSWORD));
        staff.setRol(rol);
        staff.setActivo(true);
        usuarioRepository.saveAndFlush(staff);
        return jwtService.generarToken(userDetailsService.loadUserByUsername(email));
    }

    private String payloadUsuario(String nombre, String email, String rol, boolean activo) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "nombre", nombre,
                "apellido", "Prueba",
                "email", email,
                "rol", rol,
                "activo", activo));
    }
}
