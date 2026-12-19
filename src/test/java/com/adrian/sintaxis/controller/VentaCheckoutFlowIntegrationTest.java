package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.adrian.sintaxis.service.VentaService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reproduce el flujo real de la tienda:
 * registro/login de ROLE_CLIENTE -> procesarCompraConMetodo construye el payload
 * (sin idCliente y sin confirmPassword) -> POST /api/ventas con JWT real.
 *
 * Se ejecuta contra H2 en memoria con el perfil "test", nunca contra PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VentaCheckoutFlowIntegrationTest {

    private static final String EMAIL = "checkout.flow@sintaxis.test";
    private static final String PASSWORD = "password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private VentaService ventaService;

    @PersistenceContext
    private EntityManager entityManager;

    private Long idProducto;

    @BeforeEach
    void setUp() {
        Celular celular = new Celular();
        celular.setNombre("Celular Checkout Flow");
        celular.setDescripcion("Producto de prueba para el flujo de compra");
        celular.setPrecio(1000.0);
        celular.setStock(10);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Flow");
        celular.setAlmacenamientoGB(128);
        celular.setRamGB(8);
        celular.setColor("Negro");
        celular.setProcesador("Test");
        celular.setPantallaPulgadas(6.1);
        celular.setBateriaMAh(4000);
        celular.setSistemaOperativo("Android");
        celular.setEsLibre(true);
        idProducto = celularRepository.save(celular).getIdProducto();
    }

    @Test
    void clienteAutenticadoPuedeComprarConElPayloadExactoDeProcesarCompraConMetodo() throws Exception {
        String token = registrarYLogin();

        // Payload exacto que envía procesarCompraConMetodo: sin idCliente y sin
        // confirmPassword, porque la compra se vincula al perfil del JWT.
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idVenta").isNumber())
                .andExpect(jsonPath("$.idCliente").isNumber())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.metodoPago").value("EFECTIVO"))
                .andExpect(jsonPath("$.detalles[0].nombreProducto").value("Celular Checkout Flow"))
                .andExpect(jsonPath("$.detalles[0].productoNombre").value("Celular Checkout Flow"))
                .andExpect(jsonPath("$.detalles[0].cantidad").value(1))
                .andExpect(jsonPath("$.detalles[0].precioUnitario").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].subtotalDetalle").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].subtotal").value(1000.0))
                .andReturn();

        JsonNode venta = objectMapper.readTree(result.getResponse().getContentAsString());
        Long idVenta = venta.get("idVenta").asLong();

        Venta persistida = ventaRepository.findById(idVenta).orElseThrow();
        assertThat(persistida.getCliente()).isNotNull();
        assertThat(persistida.getCliente().getEmail()).isEqualTo(EMAIL);
        assertThat(persistida.isPuntosOtorgados()).isFalse();
        assertThat(persistida.isStockRestaurado()).isFalse();
        assertThat(persistida.getDetalles()).hasSize(1);
        assertThat(persistida.getDetalles().get(0).getProducto().getNombre()).isEqualTo("Celular Checkout Flow");
        assertThat(persistida.getDetalles().get(0).getCantidad()).isEqualTo(1);
        assertThat(persistida.getDetalles().get(0).getPrecioUnitario()).isEqualTo(1000.0);
        assertThat(persistida.getDetalles().get(0).getSubtotal()).isEqualTo(1000.0);
    }

    @Test
    void clienteConPrecioDescuentoYTotalForjadosEsIgnoradoYSeRecalculaDesdeBd() throws Exception {
        String token = registrarYLogin();

        // El navegador nunca envía precio/descuento/total; si un cliente malicioso
        // los forja, el backend debe ignorarlos y recalcular desde la base de datos.
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "descuento": 999.99,
                  "total": 1,
                  "detalles": [ { "idProducto": %d, "cantidad": 1, "precio": 1 } ]
                }
                """.formatted(idProducto);

        mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(1000.0))
                .andExpect(jsonPath("$.descuento").value(0.0))
                .andExpect(jsonPath("$.total").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].precioUnitario").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].subtotalDetalle").value(1000.0));
    }

    @Test
    void elClienteVeLosDetallesItemizadosEnSuPerfil() throws Exception {
        String token = registrarYLogin();
        Long idVenta = comprarEfectivo(token, 2);

        mockMvc.perform(get("/api/clientes/mi-perfil")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historialCompras[0].idVenta").value(idVenta))
                .andExpect(jsonPath("$.historialCompras[0].detalles[0].productoNombre").value("Celular Checkout Flow"))
                .andExpect(jsonPath("$.historialCompras[0].detalles[0].cantidad").value(2))
                .andExpect(jsonPath("$.historialCompras[0].detalles[0].precioUnitario").value(1000.0))
                .andExpect(jsonPath("$.historialCompras[0].detalles[0].subtotalDetalle").value(2000.0))
                .andExpect(jsonPath("$.historialCompras[0].detalles[0].subtotal").value(2000.0));
    }

    @Test
    void elAdminVeLosDetallesItemizadosEnVentas() throws Exception {
        String token = registrarYLogin();
        Long idVenta = comprarEfectivo(token, 3);

        mockMvc.perform(get("/api/ventas/{id}", idVenta).with(user("admin@sintaxis.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idVenta").value(idVenta))
                .andExpect(jsonPath("$.emailCliente").value(EMAIL))
                .andExpect(jsonPath("$.detalles[0].productoNombre").value("Celular Checkout Flow"))
                .andExpect(jsonPath("$.detalles[0].cantidad").value(3))
                .andExpect(jsonPath("$.detalles[0].precioUnitario").value(1000.0))
                .andExpect(jsonPath("$.detalles[0].subtotalDetalle").value(3000.0))
                .andExpect(jsonPath("$.detalles[0].subtotal").value(3000.0));

        mockMvc.perform(get("/api/ventas").with(user("admin@sintaxis.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].detalles[0].productoNombre").value("Celular Checkout Flow"))
                .andExpect(jsonPath("$[0].detalles[0].subtotalDetalle").value(3000.0));
    }

    @Test
    void adminConfirmationAwardsAndPersistsVipPoints() throws Exception {
        String token = registrarYLogin();
        Long idVenta = comprarEfectivo(token, 2); // total 2000, config 10 pesos/punto => 200 pts

        confirmarEstadoAdmin(idVenta, "Pagada");

        entityManager.flush();
        entityManager.clear();

        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        Cliente cliente = clienteRepository.findFirstByEmail(EMAIL).orElseThrow();

        assertThat(venta.isPuntosOtorgados()).isTrue();
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(200);
        assertThat(cliente.isEsVip()).isTrue();

        // Repetir la confirmación no debe duplicar los puntos.
        confirmarEstadoAdmin(idVenta, "Pagada");
        entityManager.flush();
        entityManager.clear();

        Cliente clienteTrasRepetir = clienteRepository.findFirstByEmail(EMAIL).orElseThrow();
        assertThat(clienteTrasRepetir.getPuntosAcumulados()).isEqualTo(200);
    }

    @Test
    void directEntregadaConfirmationAlsoAwardsPoints() throws Exception {
        String token = registrarYLogin();
        Long idVenta = comprarEfectivo(token, 1); // total 1000 => 100 pts

        confirmarEstadoAdmin(idVenta, "Entregada");

        entityManager.flush();
        entityManager.clear();

        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        Cliente cliente = clienteRepository.findFirstByEmail(EMAIL).orElseThrow();

        assertThat(venta.getEstado()).isEqualTo("Entregada");
        assertThat(venta.isPuntosOtorgados()).isTrue();
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(100);
    }

    @Test
    void approvedMercadoPagoWebhookPersistsPoints() throws Exception {
        String token = registrarYLogin();
        Long idVenta = comprarOnline(token);

        Venta antesDelWebhook = ventaRepository.findById(idVenta).orElseThrow();
        ventaService.aplicarResultadoPago(
                idVenta, 777L, "approved", "accredited",
                BigDecimal.valueOf(antesDelWebhook.getTotal()));

        entityManager.flush();
        entityManager.clear();

        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        Cliente cliente = clienteRepository.findFirstByEmail(EMAIL).orElseThrow();

        assertThat(venta.getEstado()).isEqualTo("Pagada");
        assertThat(venta.getMpPaymentId()).isEqualTo(777L);
        assertThat(venta.isPuntosOtorgados()).isTrue();
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(100);
    }

    private void confirmarEstadoAdmin(Long idVenta, String estado) throws Exception {
        mockMvc.perform(patch("/api/ventas/{id}/estado", idVenta)
                        .param("estado", estado)
                        .with(user("admin@sintaxis.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(estado));
    }

    private Long comprarOnline(String token) throws Exception {
        String payload = """
                {
                  "metodoPago": "MERCADO_PAGO_CREDITO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("idVenta").asLong();
    }

    private Long comprarEfectivo(String token, int cantidad) throws Exception {
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": %d } ]
                }
                """.formatted(idProducto, cantidad);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("idVenta").asLong();
    }

    @Test
    void clienteAutenticadoPuedeIniciarCompraOnlineSinConfirmPassword() throws Exception {
        String token = registrarYLogin();

        String payload = """
                {
                  "metodoPago": "MERCADO_PAGO_CREDITO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 2 } ]
                }
                """.formatted(idProducto);

        mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andExpect(jsonPath("$.metodoPago").value("MERCADO_PAGO_CREDITO"));
    }

    @Test
    void payloadLegacyConConfirmPasswordNoRompeElCheckout() throws Exception {
        String token = registrarYLogin();

        // Compatibilidad: si un frontend cacheado todavía envía confirmPassword
        // del flujo de step-up, el backend no debe rechazar el payload.
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "confirmPassword": "password123",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());
    }

    @Test
    void compraSinSesionSigueBloqueadaCon401() throws Exception {
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        mockMvc.perform(post("/api/ventas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());
    }

    private String registrarYLogin() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "nombre", "Checkout",
                                "apellido", "Flow",
                                "email", EMAIL,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated());

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "email", EMAIL,
                                "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }
}
