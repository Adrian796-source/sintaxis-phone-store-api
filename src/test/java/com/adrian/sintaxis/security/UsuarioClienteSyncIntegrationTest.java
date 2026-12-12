package com.adrian.sintaxis.security;

import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifica con infraestructura real (H2 + JPA + MockMvc) que Usuario y Cliente
 * mantienen sincronizados los campos compartidos en ambas direcciones.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(roles = "ADMIN")
class UsuarioClienteSyncIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Test
    void editingCliente_isReflectedInUserApiAndLinkedUsuario() throws Exception {
        String email = "sync.cliente.a.usuario@sintaxis.test";
        Usuario usuario = crearUsuarioCliente(email, "111222333", "Calle Inicial 100");

        Cliente cliente = usuario.getCliente();
        assertThat(cliente).isNotNull();

        String nuevoEmail = "sync.cliente.actualizado@sintaxis.test";
        mockMvc.perform(put("/api/clientes/{id}", cliente.getIdCliente())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana Actualizada",
                                "apellido", "Gómez Díaz",
                                "email", nuevoEmail,
                                "telefono", "999888777",
                                "direccion", "Av. Nueva 456"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/usuarios/{id}", usuario.getIdUsuario()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Ana Actualizada"))
                .andExpect(jsonPath("$.apellido").value("Gómez Díaz"))
                .andExpect(jsonPath("$.email").value(nuevoEmail))
                .andExpect(jsonPath("$.telefono").value("999888777"))
                .andExpect(jsonPath("$.direccion").value("Av. Nueva 456"));

        Usuario recargado = usuarioRepository.findById(usuario.getIdUsuario()).orElseThrow();
        assertThat(recargado.getNombre()).isEqualTo("Ana Actualizada");
        assertThat(recargado.getApellido()).isEqualTo("Gómez Díaz");
        assertThat(recargado.getEmail()).isEqualTo(nuevoEmail);
    }

    @Test
    void editingUsuario_updatesLinkedClienteContactFields() throws Exception {
        String email = "sync.usuario.a.cliente@sintaxis.test";
        Usuario usuario = crearUsuarioCliente(email, "111222333", "Calle Inicial 100");

        String nuevoEmail = "sync.usuario.actualizado@sintaxis.test";
        mockMvc.perform(put("/api/auth/usuarios/{id}", usuario.getIdUsuario())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana Usuario",
                                "apellido", "Pérez",
                                "email", nuevoEmail,
                                "telefono", "444555666",
                                "direccion", "Calle Usuario 789",
                                "rol", "CLIENTE",
                                "activo", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefono").value("444555666"))
                .andExpect(jsonPath("$.direccion").value("Calle Usuario 789"));

        Cliente recargado = clienteRepository.findById(usuario.getCliente().getIdCliente()).orElseThrow();
        assertThat(recargado.getNombre()).isEqualTo("Ana Usuario");
        assertThat(recargado.getApellido()).isEqualTo("Pérez");
        assertThat(recargado.getEmail()).isEqualTo(nuevoEmail);
        assertThat(recargado.getTelefono()).isEqualTo("444555666");
        assertThat(recargado.getDireccion()).isEqualTo("Calle Usuario 789");
    }

    @Test
    void editingCliente_rejectsEmailAlreadyUsedByAnotherUsuario() throws Exception {
        Usuario usuario = crearUsuarioCliente(
                "sync.conflicto.a@sintaxis.test", "111222333", "Calle A 100");
        crearUsuarioCliente("sync.conflicto.b@sintaxis.test", "444555666", "Calle B 200");

        mockMvc.perform(put("/api/clientes/{id}", usuario.getCliente().getIdCliente())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana",
                                "apellido", "Gómez",
                                "email", "sync.conflicto.b@sintaxis.test",
                                "telefono", "111222333",
                                "direccion", "Calle A 100"))))
                .andExpect(status().isConflict());

        Usuario sinCambios = usuarioRepository.findById(usuario.getIdUsuario()).orElseThrow();
        assertThat(sinCambios.getEmail()).isEqualTo("sync.conflicto.a@sintaxis.test");
    }

    private Usuario crearUsuarioCliente(String email, String telefono, String direccion) throws Exception {
        mockMvc.perform(post("/api/auth/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Ana",
                                "apellido", "Gómez",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE",
                                "telefono", telefono,
                                "direccion", direccion))))
                .andExpect(status().isCreated());

        return usuarioRepository.findByEmail(email).orElseThrow();
    }
}
