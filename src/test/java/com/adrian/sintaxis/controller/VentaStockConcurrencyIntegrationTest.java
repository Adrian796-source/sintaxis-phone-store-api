package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.DetalleVentaRequestDTO;
import com.adrian.sintaxis.dto.VentaRequestDTO;
import com.adrian.sintaxis.exception.StockInsuficienteException;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.VentaRepository;
import com.adrian.sintaxis.service.VentaService;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Concurrencia de stock: dos CLIENTE distintos comprando la última unidad
 * (stock = 1) con claves de idempotencia distintas deben producir exactamente
 * UNA venta y dejar el stock en 0 (nunca negativo). La petición perdedora debe
 * fallar con stock insuficiente (400), sin crear venta ni detalle. Se ejecuta
 * contra H2 en memoria (perfil "test"), nunca contra PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VentaStockConcurrencyIntegrationTest {

    private static final String EMAIL_A = "stockconc.a@sintaxis.test";
    private static final String EMAIL_B = "stockconc.b@sintaxis.test";
    private static final String EMAIL_C = "stockconc.c@sintaxis.test";
    private static final String CLAVE_A = "stock-conc-A";
    private static final String CLAVE_B = "stock-conc-B";
    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");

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
        celular.setNombre("Celular Stock Concurrencia");
        celular.setDescripcion("Producto con una sola unidad para probar la carrera de stock");
        celular.setPrecio(1000.0);
        celular.setStock(1); // última unidad
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("StockConc");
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
    void dosClientesDistintosConStockUnoCreanUnaSolaVentaYStockCero() throws Exception {
        registrarCliente(EMAIL_A);
        registrarCliente(EMAIL_B);

        VentaRequestDTO dtoA = construirDto();
        VentaRequestDTO dtoB = construirDto();

        List<String> resultados = ejecutarEnParalelo(
                () -> venderComo(EMAIL_A, dtoA, CLAVE_A),
                () -> venderComo(EMAIL_B, dtoB, CLAVE_B));

        // Una sola petición crea la venta; la otra pierde la carrera de stock.
        assertThat(resultados).containsExactlyInAnyOrder("creada", "stock-insuficiente");

        refrescar();
        assertThat(stockActual()).isZero();
        assertThat(ventaConClave(CLAVE_A) ^ ventaConClave(CLAVE_B)).isTrue();
        // Una sola venta y un solo detalle para este producto.
        assertThat(ventasDelProducto()).isEqualTo(1);
        assertThat(detallesDelProducto()).isEqualTo(1);
    }

    @Test
    void compraSecuencialTrasAgotarStockEsRechazadaSinDecrementar() throws Exception {
        registrarCliente(EMAIL_C);

        // Primera compra: consume la última unidad.
        String primero = venderComo(EMAIL_C, construirDto(), "stock-sec-1");
        assertThat(primero).isEqualTo("creada");

        refrescar();
        assertThat(stockActual()).isZero();

        // Segunda compra sobre el mismo producto agotado: debe fallar con 400.
        String segundo = venderComo(EMAIL_C, construirDto(), "stock-sec-2");
        assertThat(segundo).isEqualTo("stock-insuficiente");

        refrescar();
        assertThat(stockActual()).isZero();
        assertThat(ventaConClave("stock-sec-1")).isTrue();
        assertThat(ventaConClave("stock-sec-2")).isFalse();
    }

    private List<String> ejecutarEnParalelo(Callable<String> a, Callable<String> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch arrancar = new CountDownLatch(1);

        List<Callable<String>> tareas = new ArrayList<>();
        for (Callable<String> tarea : List.of(a, b)) {
            tareas.add(() -> {
                listos.countDown();
                arrancar.await();
                return tarea.call();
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
        return resultados;
    }

    private String venderComo(String email, VentaRequestDTO dto, String clave) {
        autenticarCliente(email);
        try {
            ventaService.guardarConIdempotencia(dto, clave);
            return "creada";
        } catch (StockInsuficienteException ex) {
            return "stock-insuficiente";
        } catch (RuntimeException ex) {
            return "error:" + ex.getClass().getSimpleName();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private VentaRequestDTO construirDto() {
        DetalleVentaRequestDTO detalle = new DetalleVentaRequestDTO();
        detalle.setIdProducto(idProducto);
        detalle.setCantidad(1);

        VentaRequestDTO dto = new VentaRequestDTO();
        dto.setMetodoPago("EFECTIVO");
        dto.setEstado("Pendiente");
        dto.setDetalles(List.of(detalle));
        return dto;
    }

    private void registrarCliente(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nombre", "StockConc",
                                "apellido", "Cliente",
                                "email", email,
                                "password", PASSWORD,
                                "rol", "CLIENTE"))))
                .andExpect(status().isCreated());
    }

    private void autenticarCliente(String email) {
        var auth = new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private int stockActual() {
        return celularRepository.findById(idProducto).orElseThrow().getStock();
    }

    private boolean ventaConClave(String clave) {
        return ventaRepository.findByIdempotencyKey(clave).isPresent();
    }

    private long ventasDelProducto() {
        return ventaRepository.findAllWithDetalles().stream()
                .filter(v -> v.getDetalles() != null && v.getDetalles().stream()
                        .anyMatch(d -> d != null && d.getProducto() != null
                                && idProducto.equals(d.getProducto().getIdProducto())))
                .count();
    }

    private long detallesDelProducto() {
        return ventaRepository.findAllWithDetalles().stream()
                .flatMap(v -> v.getDetalles() == null
                        ? java.util.stream.Stream.empty()
                        : v.getDetalles().stream())
                .filter(d -> d != null && d.getProducto() != null
                        && idProducto.equals(d.getProducto().getIdProducto()))
                .count();
    }

    private void refrescar() {
        entityManager.clear();
    }
}
