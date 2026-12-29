package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.FirmaWebhookInvalidaException;
import com.mercadopago.exceptions.MPInvalidWebhookSignatureException;
import com.mercadopago.webhook.WebhookSignatureValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Component
public class SdkMercadoPagoSignatureValidator implements MercadoPagoSignatureValidator {

    private static final Duration DEFAULT_TOLERANCE = Duration.ofMinutes(5);

    @Value("${mercadopago.webhook.secret:}")
    private String webhookSecret;

    @Value("${mercadopago.webhook.timestamp-tolerance:PT5M}")
    private Duration timestampTolerance = DEFAULT_TOLERANCE;

    @Override
    public void validar(String xSignature, String xRequestId, String dataId) {
        if (!StringUtils.hasText(webhookSecret)) {
            throw new FirmaWebhookInvalidaException(
                    "Mercado Pago no está configurado: falta MP_WEBHOOK_SECRET");
        }
        if (!StringUtils.hasText(xSignature) || !StringUtils.hasText(dataId)) {
            throw new FirmaWebhookInvalidaException("Faltan headers o data.id del webhook");
        }

        Duration tolerance = timestampTolerance != null
                ? timestampTolerance
                : DEFAULT_TOLERANCE;

        try {
            // El SDK valida HMAC-SHA256 con comparación en tiempo constante
            // y rechaza timestamps fuera de la tolerancia configurada.
            WebhookSignatureValidator.validate(
                    xSignature, xRequestId, dataId, webhookSecret, tolerance);
        } catch (MPInvalidWebhookSignatureException ex) {
            throw new FirmaWebhookInvalidaException("Firma de webhook inválida", ex);
        }
    }
}
