package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Cliente;
import com.adrian.sintaxis.model.ConfiguracionPuntos;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.ClienteRepository;
import com.adrian.sintaxis.repository.ConfiguracionPuntosRepository;
import com.adrian.sintaxis.repository.MercadoPagoWebhookEventRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.adrian.sintaxis.service.mercadopago.MercadoPagoGateway;
import com.adrian.sintaxis.service.mercadopago.MercadoPagoWebhookService;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integración real del webhook de Mercado Pago sobre H2 en memoria (perfil
 * {@code test}): cablea el {@code MercadoPagoWebhookController}, el
 * {@code MercadoPagoWebhookService}, el validador de firma real
 * ({@code SdkMercadoPagoSignatureValidator} con secreto de test) y H2, mockeando
 * únicamente el {@code MercadoPagoGateway} (nunca se abre red). Las firmas
 * HMAC-SHA256 se calculan en el test con el mismo secreto inyectado.
 *
 * <p>Casos cubiertos: webhook {@code approved} firmado → venta Pagada + puntos
 * una vez + stock reservado una sola vez; webhook {@code pending} → venta
 * Pendiente sin puntos; duplicado {@code (data.id, type)} → ignorado sin doble
 * efecto; firma inválida/ausente → 401 sin efectos secundarios ni evento
 * guardado; estado del body ignorado (se usa el estado devuelto por la API);
 * duplicado concurrente → efecto único. La idempotencia "no degradar" de una
 * venta ya pagada ante un {@code pending} tardío está cubierta a nivel unitario
 * en {@code VentaServiceMercadoPagoTest}.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mpwebhook;DB_CLOSE_DELAY=-1"
})
class MercadoPagoWebhookIntegrationTest {

    private static final String WEBHOOK_SECRET = System.getenv()
            .getOrDefault("MP_WEBHOOK_SECRET", "clave-falsa-webhook-para-tests-123456789");
    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
    private static final double PRECIO_PRODUCTO = 1000.0;
    private static final int STOCK_INICIAL = 10;
    private static final double PESOS_POR_PUNTO = 10.0;
    private static final long PAYMENT_ID_BASE = 9_000_000_000L;

    @DynamicPropertySource
    static void webhookSecret(DynamicPropertyRegistry registry) {
        registry.add("mercadopago.webhook.secret", () -> WEBHOOK_SECRET);
    }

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

    @Autowired
    private MercadoPagoWebhookEventRepository webhookEventRepository;

    @Autowired
    private MercadoPagoWebhookService webhookService;

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoBean
    private MercadoPagoGateway mercadoPagoGateway;

    private Long idProducto;

    @BeforeEach
    void setUp() {
        ConfiguracionPuntos config = new ConfiguracionPuntos();
        config.setId(1L);
        config.setPuntosParaVip(100);
        config.setPesosPorPunto(PESOS_POR_PUNTO);
        configuracionPuntosRepository.saveAndFlush(config);

        Celular celular = new Celular();
        celular.setNombre("Celular Webhook MP");
        celular.setDescripcion("Producto para integración de webhook de Mercado Pago");
        celular.setPrecio(PRECIO_PRODUCTO);
        celular.setStock(STOCK_INICIAL);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("MP");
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
    void webhookAprobadoFirmadoMarcaPagadaOtorgaPuntosUnaVezYMantieneStockReservado() throws Exception {
        String email = emailUnico("aprobado");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "approved", "accredited", "SINTAXIS-" + venta.idVenta(), venta.total()));

        postWebhook(paymentId, "payment", "req-1", """
                {"type":"payment","data":{"id":"%d"}}
                """.formatted(paymentId))
                .andExpect(status().isOk());

        refrescar();
        Cliente cliente = clientePorEmail(email);
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isTrue();
        assertThat(cliente.getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).as("El stock queda reservado (10 - 2 = 8), sin doble descuento").isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(1);
    }

    @Test
    void webhookPendienteDejaLaVentaPendienteSinOtorgarPuntos() throws Exception {
        String email = emailUnico("pendiente");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "pending", "waiting_payment", "SINTAXIS-" + venta.idVenta(), venta.total()));

        postWebhook(paymentId, "payment", "req-1", """
                {"type":"payment","data":{"id":"%d"}}
                """.formatted(paymentId))
                .andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pendiente");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isFalse();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isZero();
        assertThat(stockActual()).isEqualTo(8);
    }

    @Test
    void webhookPendienteLuegoAprobadoAplicaTransicionUnaSolaVez() throws Exception {
        String email = emailUnico("pendiente-aprobado");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();
        String body = """
                {"type":"payment","data":{"id":"%d"}}
                """.formatted(paymentId);

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "pending", "waiting_payment", "SINTAXIS-" + venta.idVenta(), venta.total()));

        postWebhook(paymentId, "payment", "req-pending", body).andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pendiente");
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isZero();
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(1);

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "approved", "accredited", "SINTAXIS-" + venta.idVenta(), venta.total()));

        postWebhook(paymentId, "payment", "req-approved", body).andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isTrue();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(2);
        assertThat(eventosConEstado(String.valueOf(paymentId), "pending")).isEqualTo(1);
        assertThat(eventosConEstado(String.valueOf(paymentId), "approved")).isEqualTo(1);

        // Reintento exacto del approved: no vuelve a aplicar la máquina de estados.
        postWebhook(paymentId, "payment", "req-approved-2", body).andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(2);
    }

    @Test
    void webhookAprobadoParaVentaEfectivoSeIgnoraSinCambiarEstadoPuntosStockNiCamposMp() throws Exception {
        String email = emailUnico("efectivo");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaConMetodo(token, "EFECTIVO", 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "approved", "accredited", "SINTAXIS-" + venta.idVenta(), venta.total()));

        String body = """
                {"type":"payment","data":{"id":"%d"}}
                """.formatted(paymentId);

        // Se confirma con 200 para que Mercado Pago no reintente; el evento queda
        // deduplicado aunque el resultado no se aplique a la venta.
        postWebhook(paymentId, "payment", "req-efectivo", body).andExpect(status().isOk());
        postWebhook(paymentId, "payment", "req-efectivo", body).andExpect(status().isOk());

        refrescar();
        Venta persistida = ventaRepository.findById(venta.idVenta()).orElseThrow();
        assertThat(persistida.getEstado()).isEqualTo("Pendiente");
        assertThat(persistida.isPuntosOtorgados()).isFalse();
        assertThat(persistida.getMpPaymentId()).isNull();
        assertThat(persistida.getMpStatus()).isNull();
        assertThat(persistida.getMpStatusDetail()).isNull();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isZero();
        assertThat(stockActual()).as("El stock reservado (10 - 2 = 8) de la venta EFECTIVO no cambia").isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(1);
    }

    @Test
    void webhookDuplicadoSeIgnoraSinDuplicarPuntosNiStockNiEventos() throws Exception {
        String email = emailUnico("duplicado");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "approved", "accredited", "SINTAXIS-" + venta.idVenta(), venta.total()));

        String body = """
                {"type":"payment","data":{"id":"%d"}}
                """.formatted(paymentId);

        postWebhook(paymentId, "payment", "req-1", body).andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId), "payment")).isEqualTo(1);

        // Reintento exacto de Mercado Pago: se ignora sin volver a aplicar efectos.
        postWebhook(paymentId, "payment", "req-1", body).andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(1);
        assertThat(eventosDe(String.valueOf(paymentId), "payment")).isEqualTo(1);
        verify(mercadoPagoGateway, times(2)).obtenerPago(paymentId);
    }

    @Test
    void firmaInvalidaDevuelve401SinEfectosNiEventoGuardado() throws Exception {
        String email = emailUnico("firma-invalida");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        String tsActual = String.valueOf(System.currentTimeMillis() / 1000);
        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .param("data.id", String.valueOf(paymentId))
                        .param("type", "payment")
                        .header("x-signature", "ts=" + tsActual + ",v1=firma-invalida")
                        .header("x-request-id", "req-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"payment\",\"data\":{\"id\":\"" + paymentId + "\"}}"))
                .andExpect(status().isUnauthorized());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pendiente");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isFalse();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isZero();
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isZero();
    }

    @Test
    void firmaExpiradaDevuelve401SinEfectosNiEventoGuardado() throws Exception {
        String email = emailUnico("firma-expirada");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        String tsExpirado = String.valueOf((System.currentTimeMillis() / 1000) - 600);
        String dataId = String.valueOf(paymentId);
        String requestId = "req-expirado";
        String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + tsExpirado + ";";
        String firmaExpirada = "ts=" + tsExpirado + ",v1=" + hmac(manifest);

        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .param("data.id", dataId)
                        .param("type", "payment")
                        .header("x-signature", firmaExpirada)
                        .header("x-request-id", requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"payment\",\"data\":{\"id\":\"" + dataId + "\"}}"))
                .andExpect(status().isUnauthorized());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pendiente");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isFalse();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isZero();
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(dataId)).isZero();
    }

    @Test
    void firmaAusenteDevuelve401SinEfectosNiEventoGuardado() throws Exception {
        String email = emailUnico("firma-ausente");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .param("data.id", String.valueOf(paymentId))
                        .param("type", "payment")
                        .header("x-request-id", "req-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"payment\",\"data\":{\"id\":\"" + paymentId + "\"}}"))
                .andExpect(status().isUnauthorized());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pendiente");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isFalse();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isZero();
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isZero();
    }

    @Test
    void estadoDelBodySeIgnoraYSeUsaElEstadoDevueltoPorLaApi() throws Exception {
        String email = emailUnico("body-manipulado");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();

        // La API devuelve "approved" aunque el body intente forjar "rejected".
        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "approved", "accredited", "SINTAXIS-" + venta.idVenta(), venta.total()));

        String bodyManipulado = """
                {"type":"payment","data":{"id":"%d"},"status":"rejected","action":"payment.updated"}
                """.formatted(paymentId);

        postWebhook(paymentId, "payment", "req-1", bodyManipulado).andExpect(status().isOk());

        refrescar();
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isTrue();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(eventosDe(String.valueOf(paymentId))).isEqualTo(1);
    }

    @Test
    void webhookDuplicadoConcurrenteProduceUnSoloEfecto() throws Exception {
        String email = emailUnico("concurrente");
        String token = registrarCliente(email);
        VentaCreada venta = crearVentaOnline(token, 2);
        long paymentId = PAYMENT_ID_BASE + venta.idVenta();
        String dataId = String.valueOf(paymentId);

        when(mercadoPagoGateway.obtenerPago(paymentId)).thenReturn(new MercadoPagoGateway.PaymentInfo(
                paymentId, "approved", "accredited", "SINTAXIS-" + venta.idVenta(), venta.total()));

        String firma = firmar(dataId, "req-concurrente");

        int hilos = 2;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch arrancar = new CountDownLatch(1);
        List<Callable<String>> tareas = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            tareas.add(() -> {
                listos.countDown();
                arrancar.await();
                try {
                    webhookService.procesarNotificacion(firma, "req-concurrente", dataId, "payment");
                    return "ok";
                } catch (RuntimeException ex) {
                    return "error:" + ex.getClass().getSimpleName();
                }
            });
        }

        List<Future<String>> futuros = new ArrayList<>();
        for (Callable<String> tarea : tareas) {
            futuros.add(pool.submit(tarea));
        }
        listos.await();
        arrancar.countDown();

        List<String> resultados = new ArrayList<>();
        for (Future<String> futuro : futuros) {
            resultados.add(futuro.get());
        }
        pool.shutdown();

        assertThat(resultados).containsOnly("ok");

        refrescar();
        assertThat(clientePorEmail(email).getPuntosAcumulados()).isEqualTo(200);
        assertThat(stockActual()).isEqualTo(8);
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().getEstado()).isEqualTo("Pagada");
        assertThat(ventaRepository.findById(venta.idVenta()).orElseThrow().isPuntosOtorgados()).isTrue();
        assertThat(eventosDe(dataId)).isEqualTo(1);
    }

    // ===== helpers =====

    private record VentaCreada(Long idVenta, BigDecimal total) {
    }

    private String registrarCliente(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "Webhook",
                                "apellido", "MP",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private VentaCreada crearVentaOnline(String token, int cantidad) throws Exception {
        return crearVentaConMetodo(token, "MERCADO_PAGO_CREDITO", cantidad);
    }

    private VentaCreada crearVentaConMetodo(String token, String metodoPago, int cantidad) throws Exception {
        String payload = """
                {
                  "metodoPago": "%s",
                  "estado": "Pendiente",
                  "detalles": [ { "idProducto": %d, "cantidad": %d } ]
                }
                """.formatted(metodoPago, idProducto, cantidad);

        MvcResult result = mockMvc.perform(post("/api/ventas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente"))
                .andReturn();

        JsonNode venta = objectMapper.readTree(result.getResponse().getContentAsString());
        return new VentaCreada(venta.get("idVenta").asLong(), new BigDecimal(venta.get("total").asText()));
    }

    private org.springframework.test.web.servlet.ResultActions postWebhook(
            long paymentId, String tipo, String requestId, String body) throws Exception {
        return mockMvc.perform(post("/api/webhooks/mercadopago")
                .param("data.id", String.valueOf(paymentId))
                .param("type", tipo)
                .header("x-signature", firmar(String.valueOf(paymentId), requestId))
                .header("x-request-id", requestId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String firmar(String dataId, String requestId) throws Exception {
        String ts = String.valueOf(System.currentTimeMillis() / 1000);
        String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";";
        return "ts=" + ts + ",v1=" + hmac(manifest);
    }

    private String hmac(String manifest) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
    }

    private Cliente clientePorEmail(String email) {
        return clienteRepository.findFirstByEmail(email).orElseThrow();
    }

    private int stockActual() {
        return celularRepository.findById(idProducto).orElseThrow().getStock();
    }

    private String emailUnico(String prefijo) {
        return prefijo + "." + java.util.UUID.randomUUID() + "@sintaxis.test";
    }

    private void refrescar() {
        // Sin transacción de test, cada lectura del repositorio ya abre su
        // propia transacción y lee datos comprometidos. El clear solo desprende
        // el caché de primer nivel por si quedó algo residual.
        entityManager.clear();
    }

    private long eventosDe(String dataId) {
        return webhookEventRepository.findAll().stream()
                .filter(e -> dataId.equals(e.getDataId()))
                .count();
    }

    private long eventosDe(String dataId, String tipo) {
        return webhookEventRepository.findAll().stream()
                .filter(e -> dataId.equals(e.getDataId()) && tipo.equals(e.getTipo()))
                .count();
    }

    private long eventosConEstado(String dataId, String mpStatus) {
        return webhookEventRepository.findAll().stream()
                .filter(e -> dataId.equals(e.getDataId()) && mpStatus.equals(e.getMpStatus()))
                .count();
    }
}
