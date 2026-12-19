package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.DetalleVentaRequestDTO;
import com.adrian.sintaxis.dto.VentaCreacionResult;
import com.adrian.sintaxis.dto.VentaRequestDTO;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.repository.CelularRepository;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Idempotencia del checkout: dos POST con la misma clave de idempotencia
 * (header Idempotency-Key) no deben crear dos ventas ni decrementar stock dos
 * veces. Se ejecuta contra H2 en memoria (perfil "test"), nunca contra
 * PostgreSQL, y sin transacción de test para observar los commits reales.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VentaIdempotenciaIntegrationTest {

    private static final String EMAIL_REINTENTO = "idem.reintento@sintaxis.test";
    private static final String EMAIL_PARALELO = "idem.paralelo@sintaxis.test";
    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
    private static final int STOCK_INICIAL = 10;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private VentaService ventaService;

    @PersistenceContext
    private EntityManager entityManager;

    private Long idProducto;

    @BeforeEach
    void setUp() {
        Celular celular = new Celular();
        celular.setNombre("Celular Idempotencia");
        celular.setDescripcion("Producto de prueba para idempotencia de checkout");
        celular.setPrecio(1000.0);
        celular.setStock(STOCK_INICIAL);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("Idem");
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
    void reintentoConMismaClaveDevuelveLaMismaVentaYSoloDecrementaElStockUnaVez() throws Exception {
        String token = registrarCliente(EMAIL_REINTENTO);
        String clave = "idem-reintento-1";

        MvcResult primero = postVenta(token, clave);
        assertThat(primero.getResponse().getStatus()).isEqualTo(201);
        JsonNode venta1 = objectMapper.readTree(primero.getResponse().getContentAsString());
        Long idVenta = venta1.get("idVenta").asLong();

        // El reintento devuelve 200 con la misma venta, sin crear otra.
        MvcResult segundo = postVenta(token, clave);
        assertThat(segundo.getResponse().getStatus()).isEqualTo(200);
        JsonNode venta2 = objectMapper.readTree(segundo.getResponse().getContentAsString());
        assertThat(venta2.get("idVenta").asLong()).isEqualTo(idVenta);

        refrescar();
        assertThat(ventaRepository.findByIdempotencyKey(clave)).isPresent();
        assertThat(ventaRepository.findAll().stream().filter(v -> clave.equals(v.getIdempotencyKey())).count())
                .isEqualTo(1);
        assertThat(stockActual()).isEqualTo(STOCK_INICIAL - 1);
    }

    @Test
    void dosPeticionesParalelasConLaMismaClaveCreanUnaSolaVentaYDecrementanUnaVez() throws Exception {
        registrarCliente(EMAIL_PARALELO);
        String clave = "idem-paralelo-1";
        VentaRequestDTO dto = construirDto(1);

        int hilos = 2;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch arrancar = new CountDownLatch(1);
        List<Callable<String>> tareas = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            tareas.add(() -> {
                autenticarCliente(EMAIL_PARALELO);
                listos.countDown();
                arrancar.await();
                try {
                    VentaCreacionResult r = ventaService.guardarConIdempotencia(dto, clave);
                    return r.replay() ? "replay" : "creada";
                } catch (RuntimeException ex) {
                    return "conflicto:" + ex.getClass().getSimpleName();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        }

        List<Future<String>> futuros = new ArrayList<>();
        for (Callable<String> tarea : tareas) {
            futuros.add(pool.submit(tarea));
        }
        // Deja que ambos hilos estén listos y arranca a la vez para maximizar la carrera.
        listos.await();
        arrancar.countDown();

        List<String> resultados = new ArrayList<>();
        for (Future<String> futuro : futuros) {
            resultados.add(futuro.get());
        }
        pool.shutdown();

        // Una petición crea la venta; la otra o bien la devuelve como reintento
        // o bien recibe conflicto (409). Nunca dos ventas.
        assertThat(resultados).anyMatch("creada"::equals);

        refrescar();
        assertThat(ventaRepository.findByIdempotencyKey(clave)).isPresent();
        assertThat(ventaRepository.findAll().stream().filter(v -> clave.equals(v.getIdempotencyKey())).count())
                .isEqualTo(1);
        assertThat(stockActual()).isEqualTo(STOCK_INICIAL - 1);
    }

    private VentaRequestDTO construirDto(int cantidad) {
        DetalleVentaRequestDTO detalle = new DetalleVentaRequestDTO();
        detalle.setIdProducto(idProducto);
        detalle.setCantidad(cantidad);

        VentaRequestDTO dto = new VentaRequestDTO();
        dto.setMetodoPago("EFECTIVO");
        dto.setEstado("Pendiente");
        dto.setDetalles(List.of(detalle));
        return dto;
    }

    private String registrarCliente(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Idempotencia",
                                "apellido", "Checkout",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private MvcResult postVenta(String token, String clave) throws Exception {
        String payload = """
                {
                  "metodoPago": "EFECTIVO",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": 1 } ]
                }
                """.formatted(idProducto);

        return mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(jsonPath("$.idVenta").isNumber())
                .andReturn();
    }

    private void autenticarCliente(String email) {
        var auth = new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private int stockActual() {
        return celularRepository.findById(idProducto).orElseThrow().getStock();
    }

    private void refrescar() {
        // Detach del caché de primer nivel para leer el stock/totales frescos
        // tras los commits de las transacciones de servicio.
        entityManager.clear();
    }
}
