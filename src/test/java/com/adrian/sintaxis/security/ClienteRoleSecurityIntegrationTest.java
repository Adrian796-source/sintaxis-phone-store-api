package com.adrian.sintaxis.security;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría de seguridad del rol CLIENTE con flujo HTTP real (JWT, BCrypt,
 * filtros de Spring Security y H2 del perfil test). No usa @WithMockUser:
 * cada petición viaja con el token real emitido por /api/auth/login o
 * /api/auth/register.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:clienterolesecurity;DB_CLOSE_DELAY=-1"
})
@Transactional
class ClienteRoleSecurityIntegrationTest {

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
    private CelularRepository celularRepository;

    @Autowired
    private VentaRepository ventaRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private record ClienteRegistrado(String email, String token, Long idCliente) {
    }

    // ==================== ZERO-TRUST CHECKOUT ====================

    @Test
    void checkoutRecalculaPrecioYDescuentoDesdeLaBaseIgnorandoPayloadForjado() throws Exception {
        Long idProducto = crearProducto("Auditoria Precio", 1000.0, 5);
        ClienteRegistrado cliente = registrarCliente("aud.price@sintaxis.test");

        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pagada",
                  "descuento": 9999.0,
                  "subtotal": 1.0,
                  "total": 1.0,
                  "detalles": [
                    {
                      "idProducto": %d,
                      "cantidad": 1,
                      "precioUnitario": 1.0,
                      "subtotal": 1.0
                    }
                  ]
                }
                """.formatted(idProducto);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + cliente.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.subtotal").value(1000.0))
                .andExpect(jsonPath("$.descuento").value(0.0))
                .andExpect(jsonPath("$.total").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].precioUnitario").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].subtotal").value(1000.0))
                .andReturn();

        Long idVenta = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("idVenta").asLong();

        entityManager.flush();
        entityManager.clear();

        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        assertThat(venta.getEstado()).isEqualTo("Pendiente");
        assertThat(venta.getSubtotal()).isEqualTo(1000.0);
        assertThat(venta.getDescuento()).isEqualTo(0.0);
        assertThat(venta.getTotal()).isEqualTo(1000.0);
        assertThat(venta.getDetalles()).hasSize(1);
        assertThat(venta.getDetalles().get(0).getPrecioUnitario()).isEqualTo(1000.0);
        assertThat(venta.getDetalles().get(0).getSubtotal()).isEqualTo(1000.0);
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(4);
    }

    @Test
    void checkoutRechazaCantidadMayorAlStockSinCrearVentaNiModificarStock() throws Exception {
        Long idProducto = crearProducto("Auditoria Sobreventa", 500.0, 3);
        ClienteRegistrado cliente = registrarCliente("aud.overstock@sintaxis.test");
        long ventasAntes = ventaRepository.count();

        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + cliente.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ventaPayload(idProducto, 4)))
                .andExpect(status().isBadRequest());

        entityManager.flush();
        entityManager.clear();
        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    void checkoutAceptaCantidadIgualAlStockYLoDejaEnCero() throws Exception {
        Long idProducto = crearProducto("Auditoria Stock Exacto", 200.0, 2);
        ClienteRegistrado cliente = registrarCliente("aud.exactstock@sintaxis.test");

        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + cliente.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ventaPayload(idProducto, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(400.0));

        entityManager.flush();
        entityManager.clear();
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isZero();

        // Un segundo intento ya no tiene stock disponible.
        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + cliente.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ventaPayload(idProducto, 1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkoutIgnoraIdClienteDelBodyYUsaElClienteDelToken() throws Exception {
        Long idProducto = crearProducto("Auditoria Identidad", 300.0, 5);
        ClienteRegistrado atacante = registrarCliente("aud.atacante@sintaxis.test");
        ClienteRegistrado victima = registrarCliente("aud.victima@sintaxis.test");

        String payload = """
                {
                  "idCliente": %d,
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(victima.idCliente(), idProducto);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + atacante.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        Long idVenta = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("idVenta").asLong();

        entityManager.flush();
        entityManager.clear();
        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        assertThat(venta.getCliente().getIdCliente()).isEqualTo(atacante.idCliente());
        assertThat(venta.getCliente().getIdCliente()).isNotEqualTo(victima.idCliente());

        // La víctima no ve la venta en su historial; el atacante sí.
        mockMvc.perform(get("/api/ventas/mis-ventas")
                        .header(AUTHORIZATION, "Bearer " + victima.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/ventas/mis-ventas")
                        .header(AUTHORIZATION, "Bearer " + atacante.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idVenta").value(idVenta));
    }

    @Test
    // Sin transacción de test: cada request HTTP confirma o revierte en su
    // propia transacción real, permitiendo observar el rollback del stock.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void checkoutRevierteStockDeTodasLasLineasSiUnaFalla() throws Exception {
        Long idProductoOk = crearProducto("Auditoria Rollback OK", 100.0, 5);
        Long idProductoSinStock = crearProducto("Auditoria Rollback Falta", 100.0, 1);
        ClienteRegistrado cliente = registrarCliente("aud.rollback@sintaxis.test");
        long ventasAntes = ventaRepository.count();

        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [
                    { "idProducto": %d, "cantidad": 2 },
                    { "idProducto": %d, "cantidad": 5 }
                  ]
                }
                """.formatted(idProductoOk, idProductoSinStock);

        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + cliente.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(celularRepository.findById(idProductoOk).orElseThrow().getStock()).isEqualTo(5);
        assertThat(celularRepository.findById(idProductoSinStock).orElseThrow().getStock()).isEqualTo(1);
    }

    @Test
    void checkoutRechazaDesbordeDeCantidadEnLineasDuplicadasSinInflarStock() throws Exception {
        Long idProducto = crearProducto("Auditoria Overflow", 100.0, 5);
        ClienteRegistrado cliente = registrarCliente("aud.overflow@sintaxis.test");
        long ventasAntes = ventaRepository.count();

        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [
                    { "idProducto": %d, "cantidad": 1500000000 },
                    { "idProducto": %d, "cantidad": 1500000000 }
                  ]
                }
                """.formatted(idProducto, idProducto);

        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + cliente.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        entityManager.flush();
        entityManager.clear();
        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(5);
    }

    @Test
    void checkoutValidaEntradasInvalidasSinDevolver500() throws Exception {
        Long idProducto = crearProducto("Auditoria Validacion", 100.0, 5);
        ClienteRegistrado cliente = registrarCliente("aud.validation@sintaxis.test");
        String token = cliente.token();

        // Carrito vacío / sin detalles.
        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"metodoPago":"EFECTIVO","estado":"Pendiente","detalles":[]}
                                """))
                .andExpect(status().isBadRequest());

        // Cantidad cero y negativa.
        for (int cantidad : new int[]{0, -1}) {
            String payload = """
                    {"metodoPago":"EFECTIVO","estado":"Pendiente",
                     "detalles":[{"idProducto":%d,"cantidad":%d}]}
                    """.formatted(idProducto, cantidad);
            mockMvc.perform(post("/api/ventas")
                            .header(AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest());
        }

        // Cantidad gigantesca en una sola línea.
        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ventaPayload(idProducto, Integer.MAX_VALUE)))
                .andExpect(status().isBadRequest());

        // Producto inexistente.
        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ventaPayload(999_999_999L, 1)))
                .andExpect(status().isNotFound());

        // JSON malformado: 400 con cuerpo JSON, nunca 401 (que cerraría la sesión) ni 500.
        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"metodoPago\": \"EFECTIVO\", "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").isNotEmpty());

        // Validación de Bean Validation también responde 400 con detalle.
        mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"metodoPago":"EFECTIVO","estado":"Pendiente","detalles":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    // ==================== AUTH / OWNERSHIP / RBAC ====================

    @Test
    void sinTokenDevuelve401YTokenInvalidoOExpiradoTambien() throws Exception {
        ClienteRegistrado cliente = registrarCliente("aud.401@sintaxis.test");

        mockMvc.perform(get("/api/ventas/mis-ventas"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/perfil"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ventas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/clientes/mi-perfil"))
                .andExpect(status().isUnauthorized());

        // Token malformado.
        mockMvc.perform(get("/api/auth/perfil")
                        .header(AUTHORIZATION, "Bearer token-malformado"))
                .andExpect(status().isUnauthorized());

        // Token expirado firmado con la misma clave del entorno de test.
        String expirado = Jwts.builder()
                .subject(cliente.email())
                .claim("rol", "ROLE_CLIENTE")
                .issuedAt(new Date(System.currentTimeMillis() - 60_000))
                .expiration(new Date(System.currentTimeMillis() - 1_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/auth/perfil")
                        .header(AUTHORIZATION, "Bearer " + expirado))
                .andExpect(status().isUnauthorized());

        // Token válido tras logout queda en blacklist.
        mockMvc.perform(get("/api/auth/perfil")
                        .header(AUTHORIZATION, "Bearer " + cliente.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/logout")
                        .header(AUTHORIZATION, "Bearer " + cliente.token()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/perfil")
                        .header(AUTHORIZATION, "Bearer " + cliente.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usuarioDesactivadoNoPuedeUsarTokenNiIniciarSesion() throws Exception {
        ClienteRegistrado cliente = registrarCliente("aud.disabled@sintaxis.test");

        Usuario usuario = usuarioRepository.findByEmail(cliente.email()).orElseThrow();
        usuario.setActivo(false);
        usuarioRepository.saveAndFlush(usuario);

        mockMvc.perform(get("/api/auth/perfil")
                        .header(AUTHORIZATION, "Bearer " + cliente.token()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", cliente.email(),
                                "password", PASSWORD))))
                .andExpect(status().isForbidden());
    }

    @Test
    void clienteRecibe403EnTodosLosEndpointsAdministrativos() throws Exception {
        ClienteRegistrado cliente = registrarCliente("aud.rbac@sintaxis.test");
        String token = cliente.token();
        String productoJson = """
                {"nombre":"Intento","precio":1.0,"stock":1,"marca":"X","modelo":"X",
                 "almacenamientoGB":128,"ramGB":8,"procesador":"X","pantallaPulgadas":6.0,
                 "bateriaMAh":4000,"sistemaOperativo":"Android"}
                """;
        String clienteJson = """
                {"nombre":"Intento","apellido":"Cliente","email":"intento.rbac@sintaxis.test",
                 "telefono":"111222333","direccion":"Calle Falsa 123"}
                """;
        String usuarioJson = """
                {"nombre":"Intento","apellido":"Staff","email":"intento.staff@sintaxis.test",
                 "password":"password123","rol":"ADMIN"}
                """;
        String subcategoriaJson = """
                {"nombre":"Intento","tipo":"CELULAR"}
                """;
        String updateUsuarioJson = """
                {"nombre":"Intento","apellido":"Staff","email":"intento.staff@sintaxis.test",
                 "rol":"ADMIN","activo":true}
                """;

        // Productos: celulares y accesorios.
        mockMvc.perform(post("/api/celulares").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(productoJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/celulares/1").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(productoJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/celulares/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/celulares/1/stock").param("cantidad", "5")
                        .header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/accesorios").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(productoJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/accesorios/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/accesorios/1/stock").param("cantidad", "5")
                        .header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        // Subcategorías.
        mockMvc.perform(post("/api/subcategorias").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(subcategoriaJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/subcategorias/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        // Usuarios (auth/usuarios).
        mockMvc.perform(post("/api/auth/usuarios").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(usuarioJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/usuarios").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/usuarios/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/auth/usuarios/1").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(updateUsuarioJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/auth/usuarios/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/auth/clientes-sin-usuario").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        // Clientes.
        mockMvc.perform(post("/api/clientes").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(clienteJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/clientes").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/clientes/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/clientes/1").header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(clienteJson))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/clientes/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/clientes/1/puntos").param("puntos", "100")
                        .header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        // Ventas/backoffice.
        mockMvc.perform(get("/api/ventas").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ventas/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ventas/cliente/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ventas/reportes/por-estado").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/ventas/1/estado").param("estado", "Pagada")
                        .header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/ventas/1").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void clienteNoPuedeAccederNiPagarVentasDeOtroCliente() throws Exception {
        Long idProducto = crearProducto("Auditoria Ownership", 400.0, 5);
        ClienteRegistrado duenio = registrarCliente("aud.duenio@sintaxis.test");
        ClienteRegistrado ajeno = registrarCliente("aud.ajeno@sintaxis.test");

        String payloadOnline = """
                {
                  "metodoPago": "MERCADO_PAGO_CREDITO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        MvcResult creada = mockMvc.perform(post("/api/ventas")
                        .header(AUTHORIZATION, "Bearer " + duenio.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadOnline))
                .andExpect(status().isCreated())
                .andReturn();
        Long idVentaDuenio = objectMapper.readTree(creada.getResponse().getContentAsString())
                .get("idVenta").asLong();

        // El otro cliente no puede leer la venta ni su detalle por ID.
        mockMvc.perform(get("/api/ventas/" + idVentaDuenio)
                        .header(AUTHORIZATION, "Bearer " + ajeno.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/ventas/cliente/" + duenio.idCliente())
                        .header(AUTHORIZATION, "Bearer " + ajeno.token()))
                .andExpect(status().isForbidden());

        // Tampoco puede generar una preferencia de pago para la venta ajena.
        mockMvc.perform(post("/api/pagos/crear-preferencia")
                        .header(AUTHORIZATION, "Bearer " + ajeno.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("idVenta", idVentaDuenio))))
                .andExpect(status().isForbidden());

        // Su propio listado solo muestra sus ventas (vacío) y el perfil es el suyo.
        mockMvc.perform(get("/api/ventas/mis-ventas")
                        .header(AUTHORIZATION, "Bearer " + ajeno.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/clientes/mi-perfil")
                        .header(AUTHORIZATION, "Bearer " + ajeno.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCliente").value(ajeno.idCliente()));

        entityManager.flush();
        entityManager.clear();
        Venta venta = ventaRepository.findById(idVentaDuenio).orElseThrow();
        assertThat(venta.getEstado()).isEqualTo("Pendiente");
        assertThat(venta.getCliente().getIdCliente()).isEqualTo(duenio.idCliente());
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(4);

        // Venta inexistente: 404 controlado, no error dispatch ni 401/500.
        mockMvc.perform(post("/api/pagos/crear-preferencia")
                        .header(AUTHORIZATION, "Bearer " + duenio.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("idVenta", 999_999_999L))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    // ==================== HELPERS ====================

    private ClienteRegistrado registrarCliente(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Auditoria",
                                "apellido", "Cliente",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("idCliente").isNumber()).isTrue();
        return new ClienteRegistrado(
                email,
                body.get("token").asText(),
                body.get("idCliente").asLong());
    }

    private String ventaPayload(Long idProducto, int cantidad) {
        return """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": %d } ]
                }
                """.formatted(idProducto, cantidad);
    }

    private Long crearProducto(String nombre, double precio, int stock) {
        Celular celular = new Celular();
        celular.setNombre(nombre);
        celular.setDescripcion("Producto de auditoría");
        celular.setPrecio(precio);
        celular.setStock(stock);
        celular.setStockMinimo(0);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Audit");
        celular.setAlmacenamientoGB(128);
        celular.setRamGB(8);
        celular.setColor("Negro");
        celular.setProcesador("Audit");
        celular.setPantallaPulgadas(6.1);
        celular.setBateriaMAh(4000);
        celular.setSistemaOperativo("Android");
        celular.setEsLibre(true);
        return celularRepository.save(celular).getIdProducto();
    }
}
