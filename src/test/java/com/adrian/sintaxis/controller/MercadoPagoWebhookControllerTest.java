package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.exception.FirmaWebhookInvalidaException;
import com.adrian.sintaxis.exception.MercadoPagoExceptionHandler;
import com.adrian.sintaxis.security.JwtService;
import com.adrian.sintaxis.security.TokenBlacklistService;
import com.adrian.sintaxis.service.mercadopago.MercadoPagoWebhookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MercadoPagoWebhookController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(MercadoPagoExceptionHandler.class)
@ActiveProfiles("test")
class MercadoPagoWebhookControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MercadoPagoWebhookService webhookService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenBlacklistService tokenBlacklistService;

    @Test
    void shouldAcceptSignedWebhook() throws Exception {
        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .param("data.id", "555")
                        .param("type", "payment")
                        .header("x-signature", "ts=1,v1=hash")
                        .header("x-request-id", "req-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"payment\",\"data\":{\"id\":\"555\"}}"))
                .andExpect(status().isOk());

        verify(webhookService).procesarNotificacion(
                eq("ts=1,v1=hash"), eq("req-1"), eq("555"), eq("payment"));
    }

    @Test
    void shouldReturn401WhenSignatureIsInvalid() throws Exception {
        doThrow(new FirmaWebhookInvalidaException("firma inválida"))
                .when(webhookService).procesarNotificacion(
                        any(), any(), any(), any());

        mockMvc.perform(post("/api/webhooks/mercadopago")
                        .param("data.id", "555")
                        .param("type", "payment")
                        .header("x-signature", "ts=1,v1=bad")
                        .header("x-request-id", "req-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"payment\",\"data\":{\"id\":\"555\"}}"))
                .andExpect(status().isUnauthorized());
    }
}
