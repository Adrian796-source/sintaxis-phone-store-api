package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.FirmaWebhookInvalidaException;
import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.adrian.sintaxis.model.MercadoPagoWebhookEvent;
import com.adrian.sintaxis.repository.MercadoPagoWebhookEventRepository;
import com.adrian.sintaxis.service.IVentaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("test")
class MercadoPagoWebhookServiceTest {

    @Mock
    private MercadoPagoSignatureValidator signatureValidator;
    @Mock
    private MercadoPagoGateway mercadoPagoGateway;
    @Mock
    private IVentaService ventaService;
    @Mock
    private MercadoPagoWebhookEventRepository webhookEventRepository;

    @InjectMocks
    private MercadoPagoWebhookService webhookService;

    @Test
    void procesarNotificacion_ShouldApplyPaymentFromServerSideLookup() {
        when(mercadoPagoGateway.obtenerPago(555L)).thenReturn(
                new MercadoPagoGateway.PaymentInfo(
                        555L, "approved", "accredited", "SINTAXIS-12", new BigDecimal("2500.00")));

        webhookService.procesarNotificacion("ts=1,v1=hash", "req-1", "555", "payment");

        verify(signatureValidator).validar("ts=1,v1=hash", "req-1", "555");
        verify(ventaService).aplicarResultadoPago(
                12L, 555L, "approved", "accredited", new BigDecimal("2500.00"));

        ArgumentCaptor<MercadoPagoWebhookEvent> eventoCaptor =
                ArgumentCaptor.forClass(MercadoPagoWebhookEvent.class);
        verify(webhookEventRepository).saveAndFlush(eventoCaptor.capture());
        assertThat(eventoCaptor.getValue().getDataId()).isEqualTo("555");
        assertThat(eventoCaptor.getValue().getTipo()).isEqualTo("payment");
    }

    @Test
    void procesarNotificacion_ShouldIgnoreDuplicateByDataIdAndType() {
        when(webhookEventRepository.existsByDataIdAndTipo("555", "payment")).thenReturn(true);

        webhookService.procesarNotificacion("ts=1,v1=hash", "req-1", "555", "payment");

        verify(signatureValidator).validar("ts=1,v1=hash", "req-1", "555");
        verifyNoInteractions(mercadoPagoGateway, ventaService);
        verify(webhookEventRepository, never()).saveAndFlush(any(MercadoPagoWebhookEvent.class));
    }

    @Test
    void procesarNotificacion_ShouldNormalizeTypeForIdempotencyKey() {
        when(webhookEventRepository.existsByDataIdAndTipo("555", "payment")).thenReturn(true);

        webhookService.procesarNotificacion("ts=1,v1=hash", "req-1", "555", " PAYMENT ");

        verify(webhookEventRepository).existsByDataIdAndTipo("555", "payment");
        verifyNoInteractions(mercadoPagoGateway, ventaService);
    }

    @Test
    void procesarNotificacion_ShouldIgnoreNonPaymentTopics() {
        webhookService.procesarNotificacion("ts=1,v1=hash", "req-1", "555", "merchant_order");

        verify(signatureValidator).validar("ts=1,v1=hash", "req-1", "555");
        verifyNoInteractions(mercadoPagoGateway, ventaService, webhookEventRepository);
    }

    @Test
    void procesarNotificacion_ShouldPropagateInvalidSignature() {
        doThrow(new FirmaWebhookInvalidaException("firma inválida"))
                .when(signatureValidator).validar(anyString(), anyString(), anyString());

        assertThatThrownBy(() -> webhookService.procesarNotificacion(
                "firma-mala", "req-1", "555", "payment"))
                .isInstanceOf(FirmaWebhookInvalidaException.class);

        verifyNoInteractions(mercadoPagoGateway, ventaService, webhookEventRepository);
    }

    @Test
    void procesarNotificacion_ShouldRejectUnknownExternalReference() {
        when(mercadoPagoGateway.obtenerPago(555L)).thenReturn(
                new MercadoPagoGateway.PaymentInfo(
                        555L, "approved", "accredited", "OTRA-REF", new BigDecimal("10.00")));

        assertThatThrownBy(() -> webhookService.procesarNotificacion(
                "ts=1,v1=hash", "req-1", "555", "payment"))
                .isInstanceOf(MercadoPagoIntegrationException.class);

        verifyNoInteractions(ventaService);
        verify(webhookEventRepository, never()).saveAndFlush(any(MercadoPagoWebhookEvent.class));
    }
}
