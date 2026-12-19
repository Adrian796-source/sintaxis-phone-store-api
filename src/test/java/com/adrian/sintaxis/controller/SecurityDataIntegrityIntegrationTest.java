package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ProductoRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifica en H2 (perfil test) los controles de seguridad e integridad:
 * escalada de privilegios en registro, endpoints ADMIN, checkout forjado y
 * protección contra sobreventa.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityDataIntegrityIntegrationTest {

    private static final String PASSWORD = "password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private AccesorioRepository accesorioRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private VentaRepository ventaRepository;

    // ==================== REGISTRO PÚBLICO ====================

    @Test
    void publicRegistrationShouldIgnoreAdminRoleAndCreateCliente() throws Exception {
        String email = "escalada@test.com";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Atacante",
                                "apellido", "Test",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "ADMIN"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("CLIENTE"));

        Usuario creado = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(creado.getRol()).isEqualTo(Rol.CLIENTE);
    }

    @Test
    void publicRegistrationShouldIgnoreIdClienteAndNotHijackExistingProfile() throws Exception {
        Cliente victima = new Cliente();
        victima.setNombre("Victima");
        victima.setApellido("Perfil");
        victima.setEmail("victima@test.com");
        victima.setActivo(true);
        victima.setFechaRegistro(LocalDateTime.now());
        victima = clienteRepository.save(victima);

        String email = "atacante@test.com";
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Atacante",
                                "apellido", "Test",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE",
                                "idCliente", victima.getIdCliente()))))
                .andExpect(status().isCreated());

        Cliente victimaRecargada = clienteRepository.findById(victima.getIdCliente()).orElseThrow();
        assertThat(victimaRecargada.getUsuario()).isNull();

        Usuario atacante = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(atacante.getCliente()).isNotNull();
        assertThat(atacante.getCliente().getIdCliente()).isNotEqualTo(victima.getIdCliente());
    }

    // ==================== ENDPOINTS ADMIN ====================

    @Test
    void anonymousCannotCreateStaffUser() throws Exception {
        mockMvc.perform(post("/api/auth/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Staff",
                                "apellido", "Test",
                                "email", "anon.staff@test.com",
                                "password", PASSWORD,
                                "rol", "ADMIN"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clienteCannotCreateStaffUser() throws Exception {
        mockMvc.perform(post("/api/auth/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Staff",
                                "apellido", "Test",
                                "email", "cliente.staff@test.com",
                                "password", PASSWORD,
                                "rol", "ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanCreateStaffUser() throws Exception {
        mockMvc.perform(post("/api/auth/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Staff",
                                "apellido", "Test",
                                "email", "admin.staff@test.com",
                                "password", PASSWORD,
                                "rol", "EMPLEADO"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("EMPLEADO"));

        assertThat(usuarioRepository.findByEmail("admin.staff@test.com")).isPresent();
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clienteCannotListClientsWithoutUser() throws Exception {
        mockMvc.perform(get("/api/auth/clientes-sin-usuario"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanListClientsWithoutUser() throws Exception {
        mockMvc.perform(get("/api/auth/clientes-sin-usuario"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clienteCannotAssociateClienteToUsuario() throws Exception {
        mockMvc.perform(patch("/api/auth/usuarios/1/asociar-cliente")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idCliente\":1}"))
                .andExpect(status().isForbidden());
    }

    // ==================== CHECKOUT FORJADO ====================

    @Test
    void clienteCannotForgePaidStateOrDiscount() throws Exception {
        Long idProducto = crearProducto("Checkout Forjado", 1000.0, 10);
        String email = "forjado@test.com";
        String token = registrarYLogin(email);

        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pagada",
                  "descuento": 999999,
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.descuento").value(0.0))
                .andExpect(jsonPath("$.total").value(1000.0))
                .andReturn();

        Long idVenta = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("idVenta").asLong();
        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        assertThat(venta.getEstado()).isEqualTo("Pendiente");
        assertThat(venta.isPuntosOtorgados()).isFalse();
    }

    // ==================== SOBREVENTA ====================

    @Test
    void duplicateLineItemsCannotOversell() throws Exception {
        Long idProducto = crearProducto("Stock Unico", 100.0, 1);
        String email = "oversell@test.com";
        String token = registrarYLogin(email);

        // Dos líneas del mismo producto suman 2 unidades con stock 1.
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [
                    { "idProducto": %d, "cantidad": 1 },
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(idProducto, idProducto);

        mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        entityManager.clear();
        Celular producto = celularRepository.findById(idProducto).orElseThrow();
        assertThat(producto.getStock()).isEqualTo(1);
    }

    @Test
    void atomicStockDecrementNeverGoesNegative() {
        Long idProducto = crearProducto("Atomico", 50.0, 1);
        entityManager.flush();
        entityManager.clear();

        // La primera rebaja consume la única unidad; la segunda no actualiza filas.
        assertThat(productoRepository.reducirStockAtomico(idProducto, 1)).isEqualTo(1);
        assertThat(productoRepository.reducirStockAtomico(idProducto, 1)).isEqualTo(0);

        entityManager.clear();
        Celular producto = celularRepository.findById(idProducto).orElseThrow();
        assertThat(producto.getStock()).isZero();
    }

    // ==================== STOCK (PATCH) ====================

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clienteCannotReplenishCelularStock() throws Exception {
        Long idProducto = crearProducto("Stock Celular", 100.0, 5);

        mockMvc.perform(patch("/api/celulares/" + idProducto + "/stock")
                        .param("cantidad", "10"))
                .andExpect(status().isForbidden());

        entityManager.clear();
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(5);
    }

    @Test
    @WithMockUser(roles = "CLIENTE")
    void clienteCannotReplenishAccesorioStock() throws Exception {
        Long idProducto = crearAccesorio("Stock Accesorio", 50.0, 4);

        mockMvc.perform(patch("/api/accesorios/" + idProducto + "/stock")
                        .param("cantidad", "10"))
                .andExpect(status().isForbidden());

        entityManager.clear();
        assertThat(accesorioRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(4);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReplenishCelularStock() throws Exception {
        Long idProducto = crearProducto("Stock Admin", 100.0, 5);

        mockMvc.perform(patch("/api/celulares/" + idProducto + "/stock")
                        .param("cantidad", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(15));
    }

    @Test
    @WithMockUser(roles = "EMPLEADO")
    void empleadoCanReplenishAccesorioStock() throws Exception {
        Long idProducto = crearAccesorio("Stock Empleado", 50.0, 4);

        mockMvc.perform(patch("/api/accesorios/" + idProducto + "/stock")
                        .param("cantidad", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(10));
    }

    // ==================== HELPERS ====================

    private Long crearProducto(String nombre, double precio, int stock) {
        Celular celular = new Celular();
        celular.setNombre(nombre);
        celular.setDescripcion("Producto de prueba");
        celular.setPrecio(precio);
        celular.setStock(stock);
        celular.setStockMinimo(0);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Test");
        celular.setAlmacenamientoGB(128);
        celular.setRamGB(8);
        celular.setColor("Negro");
        celular.setProcesador("Test");
        celular.setPantallaPulgadas(6.1);
        celular.setBateriaMAh(4000);
        celular.setSistemaOperativo("Android");
        celular.setEsLibre(true);
        return celularRepository.save(celular).getIdProducto();
    }

    private Long crearAccesorio(String nombre, double precio, int stock) {
        Accesorio accesorio = new Accesorio();
        accesorio.setNombre(nombre);
        accesorio.setDescripcion("Accesorio de prueba");
        accesorio.setPrecio(precio);
        accesorio.setStock(stock);
        accesorio.setStockMinimo(0);
        accesorio.setMarca("Sintaxis");
        accesorio.setCategoria("Accesorio");
        accesorio.setFechaAlta(LocalDateTime.now());
        accesorio.setActivo(true);
        accesorio.setTipoAccesorio("Funda");
        accesorio.setColor("Negro");
        accesorio.setMaterial("Silicona");
        accesorio.setEsOriginal(true);
        return accesorioRepository.save(accesorio).getIdProducto();
    }

    private String registrarYLogin(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Cliente",
                                "apellido", "Test",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString())
                .get("token").asText();
    }
}
