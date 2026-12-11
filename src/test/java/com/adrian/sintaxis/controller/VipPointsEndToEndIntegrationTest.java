package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.ConfiguracionPuntos;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ConfiguracionPuntosRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verificación end-to-end del sistema de puntos VIP sobre H2 en memoria.
 *
 * Flujo real: alta/login de un CLIENTE por API, compra Pendiente con JWT de
 * cliente, confirmación de estado por el backoffice ADMIN y verificación de
 * puntos/stock en la base de datos. La configuración de puntos se fija en el
 * test para que la expectativa (total / pesosPorPunto) sea determinista.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VipPointsEndToEndIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
    private static final double PRECIO_PRODUCTO = 1000.0;
    private static final int STOCK_INICIAL = 10;
    private static final int PUNTOS_PARA_VIP = 100;
    private static final double PESOS_POR_PUNTO = 10.0;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private ConfiguracionPuntosRepository configuracionPuntosRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private Long idProducto;

    @BeforeEach
    void setUp() {
        ConfiguracionPuntos config = new ConfiguracionPuntos();
        config.setId(1L);
        config.setPuntosParaVip(PUNTOS_PARA_VIP);
        config.setPesosPorPunto(PESOS_POR_PUNTO);
        configuracionPuntosRepository.saveAndFlush(config);

        Celular celular = new Celular();
        celular.setNombre("Celular VIP E2E");
        celular.setDescripcion("Producto de prueba para la verificación de puntos VIP");
        celular.setPrecio(PRECIO_PRODUCTO);
        celular.setStock(STOCK_INICIAL);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("VIP");
        celular.setAlmacenamientoGB(128);
        celular.setRamGB(8);
        celular.setColor("Negro");
        celular.setProcesador("Test");
        celular.setPantallaPulgadas(6.1);
        celular.setBateriaMAh(4000);
        celular.setSistemaOperativo("Android");
        celular.setEsLibre(true);
        idProducto = celularRepository.saveAndFlush(celular).getIdProducto();
    }

    @Test
    void confirmarEnPagadaOtorgaLosPuntosCalculadosEnElServidorYReduceElStockUnaSolaVez() throws Exception {
        String email = "vip.e2e.pagada@sintaxis.test";
        String token = registrarCliente(email);

        // Payload manipulado: puntos/total enviados por el navegador deben ignorarse.
        JsonNode ventaCreada = crearVentaPendiente(token, 2);
        Long idVenta = ventaCreada.get("idVenta").asLong();

        assertThat(ventaCreada.get("estado").asText()).isEqualTo("Pendiente");
        assertThat(ventaCreada.get("subtotal").asDouble()).isEqualTo(2000.0);
        assertThat(ventaCreada.get("total").asDouble()).isEqualTo(2000.0);

        refrescar();
        assertThat(stockActual()).as("El stock se reserva al crear la venta Pendiente").isEqualTo(8);
        assertThat(clientePorEmail(email).getPuntosAcumulados())
                .as("Una venta Pendiente todavía no otorga puntos")
                .isZero();

        confirmarComoAdmin(idVenta, "Pagada");

        refrescar();
        Cliente cliente = clientePorEmail(email);
        Venta venta = ventaRepository.findById(idVenta).orElseThrow();

        // 2000 / 10 = 200 puntos, sin importar el "puntos" enviado en el payload.
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(200);
        assertThat(cliente.isEsVip()).isTrue();
        assertThat(venta.getEstado()).isEqualTo("Pagada");
        assertThat(venta.isPuntosOtorgados()).isTrue();
        assertThat(stockActual()).isEqualTo(8);

        // Segunda confirmación: los puntos y el stock no se duplican.
        confirmarComoAdmin(idVenta, "Pagada");
        refrescar();

        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);

        // Pagada -> Entregada tampoco vuelve a acreditar puntos.
        confirmarComoAdmin(idVenta, "Entregada");
        refrescar();

        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(ventaRepository.findById(idVenta).orElseThrow().getEstado()).isEqualTo("Entregada");
    }

    @Test
    void confirmarDirectamenteEnEntregadaTambienOtorgaPuntosYReduceElStock() throws Exception {
        String email = "vip.e2e.entregada@sintaxis.test";
        String token = registrarCliente(email);

        Long idVenta = crearVentaPendiente(token, 1).get("idVenta").asLong();

        refrescar();
        assertThat(stockActual()).isEqualTo(9);

        confirmarComoAdmin(idVenta, "Entregada");

        refrescar();
        Cliente cliente = clientePorEmail(email);
        Venta venta = ventaRepository.findById(idVenta).orElseThrow();

        // 1000 / 10 = 100 puntos; coincide con el umbral VIP configurado.
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(100);
        assertThat(cliente.isEsVip()).isTrue();
        assertThat(venta.getEstado()).isEqualTo("Entregada");
        assertThat(venta.isPuntosOtorgados()).isTrue();
        assertThat(stockActual()).isEqualTo(9);

        // Confirmar Entregada dos veces no duplica los puntos ni el descuento de stock.
        confirmarComoAdmin(idVenta, "Entregada");
        refrescar();

        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(100);
        assertThat(stockActual()).isEqualTo(9);
    }

    @Test
    void dobleConfirmacionPagadaNoDuplicaPuntosNiStock() throws Exception {
        String email = "vip.e2e.idempotente@sintaxis.test";
        String token = registrarCliente(email);

        Long idVenta = crearVentaPendiente(token, 2).get("idVenta").asLong();

        confirmarComoAdmin(idVenta, "Pagada");
        confirmarComoAdmin(idVenta, "Pagada");

        refrescar();
        Cliente cliente = clientePorEmail(email);

        assertThat(cliente.getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(ventaRepository.findById(idVenta).orElseThrow().isPuntosOtorgados()).isTrue();
    }

    private String registrarCliente(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Cliente",
                                "apellido", "VIP",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    private JsonNode crearVentaPendiente(String token, int cantidad) throws Exception {
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "descuento": 0.0,
                  "puntos": 999999,
                  "total": 1.0,
                  "detalles": [ { "idProducto": %d, "cantidad": %d } ]
                }
                """.formatted(idProducto, cantidad);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idVenta").isNumber())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void confirmarComoAdmin(Long idVenta, String estado) throws Exception {
        mockMvc.perform(patch("/api/ventas/{id}/estado", idVenta)
                        .param("estado", estado)
                        .with(user("admin.vip@sintaxis.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(estado));
    }

    private Cliente clientePorEmail(String email) {
        return clienteRepository.findFirstByEmail(email).orElseThrow();
    }

    private int stockActual() {
        return celularRepository.findById(idProducto).orElseThrow().getStock();
    }

    private void refrescar() {
        entityManager.flush();
        entityManager.clear();
    }
}
