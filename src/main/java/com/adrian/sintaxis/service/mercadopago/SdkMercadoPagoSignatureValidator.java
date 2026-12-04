package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.FirmaWebhookInvalidaException;
import com.mercadopago.exceptions.MPInvalidWebhookSignatureException;
import com.mercadopago.webhook.WebhookSignatureValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class SdkMercadoPagoSignatureValidator implements MercadoPagoSignatureValidator {

    @Value("${mercadopago.webhook.secret:}")
    private String webhookSecret;

    @Override
    public void validar(String xSignature, String xRequestId, String dataId) {
        if (!StringUtils.hasText(webhookSecret)) {
            throw new FirmaWebhookInvalidaException(
                    "Mercado Pago no está configurado: falta MP_WEBHOOK_SECRET");
        }
        if (!StringUtils.hasText(xSignature) || !StringUtils.hasText(dataId)) {
            throw new FirmaWebhookInvalidaException("Faltan headers o data.id del webhook");
        }

        try {
            WebhookSignatureValidator.validate(xSignature, xRequestId, dataId, webhookSecret);
        } catch (MPInvalidWebhookSignatureException ex) {
            throw new FirmaWebhookInvalidaException("Firma de webhook inválida", ex);
        }
    }
}
