package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.exception.MercadoPagoExceptionHandler;
import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.adrian.sintaxis.security.JwtService;
import com.adrian.sintaxis.security.TokenBlacklistService;
import com.adrian.sintaxis.service.MercadoPagoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MercadoPagoController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(MercadoPagoExceptionHandler.class)
@ActiveProfiles("test")
class MercadoPagoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MercadoPagoService mercadoPagoService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenBlacklistService tokenBlacklistService;

    @Test
    void estado_ShouldExposeConfigurationStatus() throws Exception {
        when(mercadoPagoService.estaConfigurado()).thenReturn(true);
        when(mercadoPagoService.esSimulacion()).thenReturn(true);

        mockMvc.perform(get("/api/pagos/estado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configurado").value(true))
                .andExpect(jsonPath("$.simulacion").value(true));
    }

    @Test
    void crearPreferencia_ShouldCancelSaleWhenMercadoPagoFails() throws Exception {
        when(mercadoPagoService.crearPreferencia(any()))
                .thenThrow(new MercadoPagoIntegrationException("Mercado Pago no configurado"));

        mockMvc.perform(post("/api/pagos/crear-preferencia")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idVenta\":15}"))
                .andExpect(status().isBadGateway());

        verify(mercadoPagoService).cancelarVentaPorFalloPago(15L);
    }
}
