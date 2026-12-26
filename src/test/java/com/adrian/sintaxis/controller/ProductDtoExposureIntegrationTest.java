package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.model.Accesorio;
import com.adrian.sintaxis.model.Celular;
import com.adrian.sintaxis.model.Rol;
import com.adrian.sintaxis.model.Usuario;
import com.adrian.sintaxis.repository.AccesorioRepository;
import com.adrian.sintaxis.repository.CelularRepository;
import com.adrian.sintaxis.repository.UsuarioRepository;
import com.adrian.sintaxis.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifica que las respuestas públicas/de CLIENTE del catálogo no expongan
 * campos internos (stockMinimo, activo) ni el reporte interno de stock bajo,
 * mientras que ADMIN/EMPLEADO siguen recibiendo esos datos para el backoffice.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProductDtoExposureIntegrationTest {

    private static final String PASSWORD = System.getenv()
            .getOrDefault("E2E_TEST_PASSWORD", "test-only-password-123");
    private static final String AUTHORIZATION = "Authorization";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CelularRepository celularRepository;

    @Autowired
    private AccesorioRepository accesorioRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserDetailsService userDetailsService;

    private Long idCelular;
    private Long idAccesorio;

    @BeforeEach
    void setUp() {
        Celular celular = new Celular();
        celular.setNombre("Celular DTO Público");
        celular.setDescripcion("Producto para verificar serialización pública");
        celular.setPrecio(1000.0);
        celular.setStock(1);
        celular.setStockMinimo(1);
        celular.setMarca("Sintaxis");
        celular.setCategoria("Celular");
        celular.setFechaAlta(LocalDateTime.now());
        celular.setActivo(true);
        celular.setModelo("DtoPublic");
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
        accesorio.setNombre("Accesorio DTO Público");
        accesorio.setDescripcion("Accesorio para verificar serialización pública");
        accesorio.setPrecio(50.0);
        accesorio.setStock(1);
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
    void publicoYClienteNoRecibenCamposInternosPeroAdminSi() throws Exception {
        // Anónimo: catálogo por ID y listado sin stockMinimo/activo.
        mockMvc.perform(get("/api/celulares/{id}", idCelular))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Celular DTO Público"))
                .andExpect(jsonPath("$.stock").value(1))
                .andExpect(jsonPath("$.stockMinimo").doesNotExist())
                .andExpect(jsonPath("$.activo").doesNotExist());

        mockMvc.perform(get("/api/accesorios/{id}", idAccesorio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Accesorio DTO Público"))
                .andExpect(jsonPath("$.stockMinimo").doesNotExist())
                .andExpect(jsonPath("$.activo").doesNotExist());

        mockMvc.perform(get("/api/celulares"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].stockMinimo").doesNotExist())
                .andExpect(jsonPath("$.content[*].activo").doesNotExist());

        String clienteToken = crearUsuarioYToken("dto.cliente." + System.nanoTime() + "@sintaxis.test", Rol.CLIENTE);
        mockMvc.perform(get("/api/celulares/{id}", idCelular)
                        .header(AUTHORIZATION, "Bearer " + clienteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockMinimo").doesNotExist())
                .andExpect(jsonPath("$.activo").doesNotExist());

        String adminToken = crearUsuarioYToken("dto.admin." + System.nanoTime() + "@sintaxis.test", Rol.ADMIN);
        mockMvc.perform(get("/api/celulares/{id}", idCelular)
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockMinimo").value(1))
                .andExpect(jsonPath("$.activo").value(true));

        mockMvc.perform(get("/api/accesorios/{id}", idAccesorio)
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockMinimo").value(1))
                .andExpect(jsonPath("$.activo").value(true));

        mockMvc.perform(get("/api/celulares")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].stockMinimo").exists());
    }

    @Test
    void reporteStockBajoRequiereRolDeBackoffice() throws Exception {
        mockMvc.perform(get("/api/celulares/stock-bajo"))
                .andExpect(status().isUnauthorized());

        String clienteToken = crearUsuarioYToken("dto.clientelb." + System.nanoTime() + "@sintaxis.test", Rol.CLIENTE);
        mockMvc.perform(get("/api/celulares/stock-bajo")
                        .header(AUTHORIZATION, "Bearer " + clienteToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/accesorios/stock-bajo")
                        .header(AUTHORIZATION, "Bearer " + clienteToken))
                .andExpect(status().isForbidden());

        String adminToken = crearUsuarioYToken("dto.adminlbs." + System.nanoTime() + "@sintaxis.test", Rol.ADMIN);
        mockMvc.perform(get("/api/celulares/stock-bajo")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].stockMinimo").exists());
    }

    @Test
    void accesorioCriticoActivoExponeStockMinimoAlStaffYApareceEnStockBajo() throws Exception {
        // El accesorio base tiene stock=1 <= stockMinimo=1 y activo=true.
        mockMvc.perform(get("/api/accesorios/{id}", idAccesorio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(1))
                .andExpect(jsonPath("$.stockMinimo").doesNotExist())
                .andExpect(jsonPath("$.activo").doesNotExist());

        String adminToken = crearUsuarioYToken("dto.critico." + System.nanoTime() + "@sintaxis.test", Rol.ADMIN);
        mockMvc.perform(get("/api/accesorios/{id}", idAccesorio)
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(1))
                .andExpect(jsonPath("$.stockMinimo").value(1))
                .andExpect(jsonPath("$.activo").value(true));

        // El catálogo paginado autenticado como staff devuelve el DTO completo.
        mockMvc.perform(get("/api/accesorios")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.idProducto == " + idAccesorio + ")].stockMinimo", hasItem(1)))
                .andExpect(jsonPath("$.content[?(@.idProducto == " + idAccesorio + ")].activo", hasItem(true)));

        // El reporte de stock bajo incluye el accesorio crítico activo.
        mockMvc.perform(get("/api/accesorios/stock-bajo")
                        .header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idProducto == " + idAccesorio + ")].stockMinimo", hasItem(1)))
                .andExpect(jsonPath("$[?(@.idProducto == " + idAccesorio + ")].activo", hasItem(true)));
    }

    private String crearUsuarioYToken(String email, Rol rol) {
        Usuario usuario = new Usuario();
        usuario.setNombre("Dto");
        usuario.setApellido("Prueba");
        usuario.setEmail(email);
        usuario.setPassword(passwordEncoder.encode(PASSWORD));
        usuario.setRol(rol);
        usuario.setActivo(true);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.generarToken(userDetailsService.loadUserByUsername(email));
    }
}
