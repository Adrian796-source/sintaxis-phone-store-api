package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.RegisterRequestDTO;
import com.adrian.sintaxis.dto.UsuarioResponseDTO;
import com.adrian.sintaxis.dto.UsuarioUpdateDTO;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regresión de atomicidad Usuario ↔ Cliente: si la actualización del Cliente
 * falla, la excepción debe propagarse sin que el controlador la capture y la
 * transacción debe revertir también los cambios del Usuario.
 *
 * Se ejecuta contra H2 real (perfil test) y sin mocks del flujo transaccional.
 */
@SpringBootTest
@ActiveProfiles("test")
@WithMockUser(roles = "ADMIN")
class UsuarioClienteRollbackIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");

    @Autowired
    private AuthController authController;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    private Long idUsuario;
    private Long idCliente;

    @AfterEach
    void limpiarDatos() {
        // Esta prueba no es @Transactional: el alta inicial sí se confirma, por
        // lo que se elimina explícitamente para no contaminar el H2 compartido.
        // Primero se rompe la FK Usuario -> Cliente para poder borrar en orden.
        if (idUsuario != null) {
            usuarioRepository.findById(idUsuario).ifPresent(usuario -> {
                usuario.setCliente(null);
                usuarioRepository.saveAndFlush(usuario);
            });
            usuarioRepository.deleteById(idUsuario);
        }
        if (idCliente != null) {
            clienteRepository.deleteById(idCliente);
        }
    }

    @Test
    void siFallaLaActualizacionDelCliente_noSePersisteElUsuario() {
        String emailOriginal = "rollback.usuario@sintaxis.test";
        UsuarioResponseDTO creado = crearCliente(emailOriginal);
        idUsuario = creado.getIdUsuario();
        idCliente = creado.getIdCliente();

        UsuarioUpdateDTO actualizacion = new UsuarioUpdateDTO();
        actualizacion.setNombre("Nombre Que No Debe Persistir");
        actualizacion.setApellido("Apellido Nuevo");
        actualizacion.setEmail("rollback.usuario.nuevo@sintaxis.test");
        actualizacion.setRol("CLIENTE");
        actualizacion.setActivo(true);
        actualizacion.setDireccion("Calle Nueva 200");
        // Excede el varchar(255) de Cliente.telefono. El fallo ocurre en el
        // flush de la transacción, después de modificar el Usuario, y debe
        // revertir ambas entidades en lugar de dejar un éxito parcial.
        actualizacion.setTelefono("9".repeat(300));

        assertThatThrownBy(() -> authController.actualizarUsuario(idUsuario, actualizacion))
                .isInstanceOf(RuntimeException.class);

        Usuario usuario = usuarioRepository.findById(idUsuario).orElseThrow();
        assertThat(usuario.getNombre()).isEqualTo("Ana");
        assertThat(usuario.getEmail()).isEqualTo(emailOriginal);

        Cliente cliente = clienteRepository.findById(idCliente).orElseThrow();
        assertThat(cliente.getNombre()).isEqualTo("Ana");
        assertThat(cliente.getTelefono()).isEqualTo("111222333");
    }

    private UsuarioResponseDTO crearCliente(String email) {
        RegisterRequestDTO dto = new RegisterRequestDTO();
        dto.setNombre("Ana");
        dto.setApellido("Gómez");
        dto.setEmail(email);
        dto.setPassword(PASSWORD);
        dto.setRol("CLIENTE");
        dto.setTelefono("111222333");
        dto.setDireccion("Calle Inicial 100");

        return authController.crearUsuarioAdmin(dto).getBody();
    }
}
