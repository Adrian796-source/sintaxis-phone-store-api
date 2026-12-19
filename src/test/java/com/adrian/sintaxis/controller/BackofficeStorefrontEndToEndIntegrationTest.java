package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.ConfiguracionPuntos;
import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ConfiguracionPuntosRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verificación integrada de los flujos de backoffice y tienda solicitados:
 * alta de productos/usuarios por ADMIN, RBAC de CLIENTE, compra anónima
 * bloqueada, compra en efectivo, stock reservado, puntos VIP server-side,
 * idempotencia de la confirmación y zero-trust sobre rol/precio.
 *
 * Todo corre sobre H2 en memoria con el perfil "test". No se mockean JWT,
 * BCrypt ni los servicios del flujo principal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BackofficeStorefrontEndToEndIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
    private static final double PRECIO_CELULAR = 1000.0;
    private static final double PRECIO_ACCESORIO = 500.0;
    private static final int STOCK_INICIAL = 10;
    private static final int PUNTOS_PARA_VIP = 100;
    private static final double PESOS_POR_PUNTO = 10.0;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private AccesorioRepository accesorioRepository;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private ConfiguracionPuntosRepository configuracionPuntosRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @PersistenceContext
    private EntityManager entityManager;

    private String adminEmail;
    private String adminPassword;
    private Long idCelular;
    private Long idAccesorio;

    @BeforeEach
    void setUp() {
        adminEmail = "admin.e2e." + System.nanoTime() + "@sintaxis.test";
        adminPassword = PASSWORD;

        ConfiguracionPuntos config = new ConfiguracionPuntos();
        config.setId(1L);
        config.setPuntosParaVip(PUNTOS_PARA_VIP);
        config.setPesosPorPunto(PESOS_POR_PUNTO);
        configuracionPuntosRepository.saveAndFlush(config);

        Usuario admin = new Usuario();
        admin.setNombre("Admin");
        admin.setApellido("Backoffice");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRol(Rol.ADMIN);
        admin.setActivo(true);
        usuarioRepository.saveAndFlush(admin);

        Celular celular = new Celular();
        celular.setNombre("Celular Base E2E");
        celular.setDescripcion("Producto base para el flujo de tienda");
        celular.setPrecio(PRECIO_CELULAR);
        celular.setStock(STOCK_INICIAL);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Base");
        celular.setAlmacenamientoGB(128);
        celular.setRamGB(8);
        celular.setColor("Negro");
        celular.setProcesador("Test");
        celular.setPantallaPulgadas(6.1);
        celular.setBateriaMAh(4000);
        celular.setSistemaOperativo("Android");
        celular.setEsLibre(true);
        idCelular = celularRepository.saveAndFlush(celular).getIdProducto();

        Accesorio accesorio = new Accesorio();
        accesorio.setNombre("Accesorio Base E2E");
        accesorio.setDescripcion("Accesorio base para el flujo de tienda");
        accesorio.setPrecio(PRECIO_ACCESORIO);
        accesorio.setStock(STOCK_INICIAL);
        accesorio.setStockMinimo(1);
        accesorio.setMarca("Sintaxis");
        accesorio.setCategoria("Accesorio");
        accesorio.setFechaAlta(LocalDateTime.now());
        accesorio.setActivo(true);
        accesorio.setTipoAccesorio("Funda");
        accesorio.setColor("Negro");
        accesorio.setMaterial("Silicona");
        accesorio.setEsOriginal(true);
        idAccesorio = accesorioRepository.saveAndFlush(accesorio).getIdProducto();
    }

    @Test
    void adminCreaProductosClienteYEmpleadoConApellidoYAmbosQuedanPersistidos() throws Exception {
        String adminToken = loginAdmin();

        String celularJson = """
                {
                  "nombre": "Galaxy E2E",
                  "descripcion": "Celular creado por ADMIN",
                  "precio": 1500.0,
                  "stock": 5,
                  "stockMinimo": 1,
                  "marca": "Samsung",
                  "modelo": "Galaxy E2E",
                  "almacenamientoGB": 256,
                  "ramGB": 12,
                  "color": "Negro",
                  "procesador": "Snapdragon",
                  "pantallaPulgadas": 6.8,
                  "bateriaMAh": 5000,
                  "sistemaOperativo": "Android 14",
                  "esLibre": true
                }
                """;
        mockMvc.perform(post("/api/celulares")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(celularJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Galaxy E2E"))
                .andExpect(jsonPath("$.stock").value(5));

        String accesorioJson = """
                {
                  "nombre": "Funda E2E",
                  "descripcion": "Accesorio creado por ADMIN",
                  "precio": 250.0,
                  "stock": 8,
                  "stockMinimo": 1,
                  "marca": "Sintaxis",
                  "tipoAccesorio": "Funda",
                  "color": "Azul",
                  "material": "Silicona",
                  "esOriginal": true
                }
                """;
        mockMvc.perform(post("/api/accesorios")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(accesorioJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Funda E2E"))
                .andExpect(jsonPath("$.stock").value(8));

        String clienteEmail = "cliente.alta." + System.nanoTime() + "@sintaxis.test";
        mockMvc.perform(post("/api/auth/usuarios")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Cliente",
                                "apellido", "ApellidoCliente",
                                "email", clienteEmail,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.apellido").value("ApellidoCliente"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"));

        Usuario clienteCreado = usuarioRepository.findByEmail(clienteEmail).orElseThrow();
        assertThat(clienteCreado.getApellido()).isEqualTo("ApellidoCliente");
        assertThat(clienteCreado.getCliente()).isNotNull();
        assertThat(clienteCreado.getCliente().getApellido()).isEqualTo("ApellidoCliente");

        String empleadoEmail = "empleado.alta." + System.nanoTime() + "@sintaxis.test";
        mockMvc.perform(post("/api/auth/usuarios")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Empleado",
                                "apellido", "ApellidoEmpleado",
                                "email", empleadoEmail,
                                "password", PASSWORD,
                                "rol", "EMPLEADO"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.apellido").value("ApellidoEmpleado"))
                .andExpect(jsonPath("$.rol").value("EMPLEADO"));

        Usuario empleadoCreado = usuarioRepository.findByEmail(empleadoEmail).orElseThrow();
        assertThat(empleadoCreado.getApellido()).isEqualTo("ApellidoEmpleado");
        assertThat(empleadoCreado.getRol()).isEqualTo(Rol.EMPLEADO);
    }

    @Test
    void roleClienteNoPuedeAccederAEndpointsDeAdministracion() throws Exception {
        String clienteToken = registrarClientePublico("cliente.rbac." + System.nanoTime() + "@sintaxis.test");

        mockMvc.perform(post("/api/celulares")
                        .header("Authorization", "Bearer " + clienteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Intento Cliente",
                                  "precio": 1.0,
                                  "stock": 1,
                                  "marca": "X",
                                  "modelo": "X",
                                  "almacenamientoGB": 1,
                                  "ramGB": 1,
                                  "procesador": "X",
                                  "pantallaPulgadas": 1.0,
                                  "bateriaMAh": 1,
                                  "sistemaOperativo": "X"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/usuarios")
                        .header("Authorization", "Bearer " + clienteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Intento",
                                "apellido", "Escalada",
                                "email", "escalada." + System.nanoTime() + "@sintaxis.test",
                                "password", PASSWORD,
                                "rol", "ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void compraAnonimaBloqueadaYCompraEfectivoReservaStockSinPuntosHastaConfirmar() throws Exception {
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 2 } ]
                }
                """.formatted(idCelular);

        mockMvc.perform(post("/api/ventas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        String clienteEmail = "cliente.compra." + System.nanoTime() + "@sintaxis.test";
        String clienteToken = registrarClientePublico(clienteEmail);

        MvcResult compra = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + clienteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.total").value(2000.0))
                .andReturn();

        Long idVenta = objectMapper.readTree(compra.getResponse().getContentAsString())
                .get("idVenta").asLong();

        refrescar();
        assertThat(stockCelular()).isEqualTo(8);
        assertThat(clientePorEmail(clienteEmail).getPuntosAcumulados()).isZero();

        // "Login again as Admin": se obtiene un token nuevo para confirmar.
        String adminToken = loginAdmin();
        confirmar(adminToken, idVenta, "Pagada");

        refrescar();
        Cliente cliente = clientePorEmail(clienteEmail);
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(200); // 2000 / 10
        assertThat(cliente.isEsVip()).isTrue();
        assertThat(stockCelular()).isEqualTo(8);

        // Segunda confirmación: no duplica puntos ni vuelve a tocar stock.
        confirmar(adminToken, idVenta, "Pagada");
        refrescar();
        assertThat(clientePorEmail(clienteEmail).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockCelular()).isEqualTo(8);
        assertThat(ventaRepository.findById(idVenta).orElseThrow().isPuntosOtorgados()).isTrue();
    }

    @Test
    void compraConCelularYAccesorioDecrementaStockDeAmbosProductosEnLaMismaTransaccion() throws Exception {
        String clienteEmail = "cliente.mixta." + System.nanoTime() + "@sintaxis.test";
        String clienteToken = registrarClientePublico(clienteEmail);

        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [
                    { "idProducto": %d, "cantidad": 1 },
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(idCelular, idAccesorio);

        MvcResult compra = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + clienteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.total").value(PRECIO_CELULAR + PRECIO_ACCESORIO))
                .andReturn();

        Long idVenta = objectMapper.readTree(compra.getResponse().getContentAsString())
                .get("idVenta").asLong();

        // Ambos productos reservan stock al crear la venta Pendiente, dentro de la
        // misma transacción que persiste la venta y sus detalles.
        refrescar();
        assertThat(stockCelular()).as("Stock del celular tras la compra").isEqualTo(STOCK_INICIAL - 1);
        assertThat(stockAccesorio()).as("Stock del accesorio tras la compra").isEqualTo(STOCK_INICIAL - 1);

        // Confirmar el pago en efectivo no vuelve a decrementar ni restaura el stock.
        String adminToken = loginAdmin();
        confirmar(adminToken, idVenta, "Pagada");

        refrescar();
        assertThat(stockCelular()).isEqualTo(STOCK_INICIAL - 1);
        assertThat(stockAccesorio()).isEqualTo(STOCK_INICIAL - 1);
    }

    @Test
    void registroPublicoFuerzaClienteIgnoraPrecioFalsoYCalculaPuntosConPrecioDeBaseDeDatos() throws Exception {
        String email = "cliente.zero.trust." + System.nanoTime() + "@sintaxis.test";

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Zero",
                                "apellido", "Trust",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "ADMIN"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("CLIENTE"));

        Usuario registrado = usuarioRepository.findByEmail(email).orElseThrow();
        assertThat(registrado.getRol()).isEqualTo(Rol.CLIENTE);

        String token = login(email, PASSWORD);

        // El token emitido es CLIENTE: no puede entrar al backoffice.
        mockMvc.perform(post("/api/celulares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nombre": "Intento",
                                  "precio": 1.0,
                                  "stock": 1,
                                  "marca": "X",
                                  "modelo": "X",
                                  "almacenamientoGB": 1,
                                  "ramGB": 1,
                                  "procesador": "X",
                                  "pantallaPulgadas": 1.0,
                                  "bateriaMAh": 1,
                                  "sistemaOperativo": "X"
                                }
                                """))
                .andExpect(status().isForbidden());

        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "descuento": 9999.0,
                  "subtotal": 1.0,
                  "total": 1.0,
                  "puntos": 999999,
                  "detalles": [ { "idProducto": %d, "cantidad": 1, "precioUnitario": 1.0, "subtotal": 1.0 } ]
                }
                """.formatted(idCelular);

        MvcResult compra = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.subtotal").value(1000.0))
                .andExpect(jsonPath("$.total").value(1000.0))
                .andReturn();

        Long idVenta = objectMapper.readTree(compra.getResponse().getContentAsString())
                .get("idVenta").asLong();

        String adminToken = loginAdmin();
        confirmar(adminToken, idVenta, "Pagada");

        refrescar();
        Cliente cliente = clientePorEmail(email);
        assertThat(cliente.getPuntosAcumulados())
                .as("Los puntos se calculan con el total real de la venta, no con el payload")
                .isEqualTo(100); // 1000 / 10
        assertThat(stockCelular()).isEqualTo(9);
    }

    private String loginAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", adminEmail,
                                "password", adminPassword))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    private String registrarClientePublico(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Cliente",
                                "apellido", "Storefront",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated());

        return login(email, PASSWORD);
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    private void confirmar(String adminToken, Long idVenta, String estado) throws Exception {
        mockMvc.perform(patch("/api/ventas/{id}/estado", idVenta)
                        .header("Authorization", "Bearer " + adminToken)
                        .param("estado", estado))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(estado));
    }

    private Cliente clientePorEmail(String email) {
        return clienteRepository.findFirstByEmail(email).orElseThrow();
    }

    private int stockCelular() {
        return celularRepository.findById(idCelular).orElseThrow().getStock();
    }

    private int stockAccesorio() {
        return accesorioRepository.findById(idAccesorio).orElseThrow().getStock();
    }

    private void refrescar() {
        entityManager.flush();
        entityManager.clear();
    }
}
