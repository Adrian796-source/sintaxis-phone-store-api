package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Flujo real del checkout simulado con perfil dev activo: cliente registrado,
 * venta Pendiente creada por la API y confirmación simulada aprobada/rechazada.
 * Sin mocks del servicio ni del JWT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@TestPropertySource(properties = {
        "mercadopago.simulation.enabled=true",
        "ventas.pendientes.chequeo-inicial-ms=3600000",
        "spring.datasource.url=jdbc:h2:mem:simulatedflow;DB_CLOSE_DELAY=-1"
})
class SimulatedPaymentFlowIntegrationTest {

    private static final String PASSWORD = "password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private VentaRepository ventaRepository;

    private Long idProducto;
    private String email;

    @BeforeEach
    void setUp() {
        email = "simulated." + java.util.UUID.randomUUID() + "@sintaxis.test";
        Celular celular = new Celular();
        celular.setNombre("Celular Simulación");
        celular.setDescripcion("Producto para checkout simulado");
        celular.setPrecio(1000.0);
        celular.setStock(5);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Sim");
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
    void approvingAFreshPendingSaleMarksItPaid() throws Exception {
        String token = registrarYLogin();
        Long idVenta = crearVentaOnline(token, 2);

        mockMvc.perform(post("/api/pagos/simulado/{idVenta}/aprobar", idVenta)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idVenta").value(idVenta))
                .andExpect(jsonPath("$.estado").value("Pagada"));

        Venta venta = ventaRepository.findById(idVenta).orElseThrow();
        assertThat(venta.getEstado()).isEqualTo("Pagada");
        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    void rejectingAFreshPendingSaleRestoresStock() throws Exception {
        String token = registrarYLogin();
        Long idVenta = crearVentaOnline(token, 2);

        mockMvc.perform(post("/api/pagos/simulado/{idVenta}/rechazar", idVenta)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Rechazada"));

        assertThat(celularRepository.findById(idProducto).orElseThrow().getStock()).isEqualTo(5);
    }

    @Test
    void secondSimulationReturnsTheRealBackendMessage() throws Exception {
        String token = registrarYLogin();
        Long idVenta = crearVentaOnline(token, 1);

        mockMvc.perform(post("/api/pagos/simulado/{idVenta}/aprobar", idVenta)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/pagos/simulado/{idVenta}/aprobar", idVenta)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("Solo se puede simular el pago de una venta Pendiente")));
    }

    private Long crearVentaOnline(String token, int cantidad) throws Exception {
        String payload = """
                {
                  "metodoPago": "MERCADO_PAGO_CREDITO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": %d } ]
                }
                """.formatted(idProducto, cantidad);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andReturn();

        JsonNode venta = objectMapper.readTree(result.getResponse().getContentAsString());
        return venta.get("idVenta").asLong();
    }

    private String registrarYLogin() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Simulación",
                                "apellido", "Pago",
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

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }
}
