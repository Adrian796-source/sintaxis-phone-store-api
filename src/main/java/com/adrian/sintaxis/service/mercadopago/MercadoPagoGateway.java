package com.adrian.sintaxis.service.mercadopago;

import java.math.BigDecimal;
import java.util.List;

/**
 * Abstracción de la integración con Mercado Pago. Permite mockear todas las
 * llamadas externas en tests sin abrir conexiones de red.
 */
public interface MercadoPagoGateway {

    PreferenceResult crearPreferencia(PreferenceCommand command);

    PaymentInfo obtenerPago(Long paymentId);

    record PreferenceItem(
            String id,
            String title,
            Integer quantity,
            BigDecimal unitPrice,
            String currencyId) {
    }

    record PreferenceCommand(
            Long idVenta,
            String externalReference,
            String notificationUrl,
            String successUrl,
            String pendingUrl,
            String failureUrl,
            String statementDescriptor,
            List<PreferenceItem> items) {
    }

    record PreferenceResult(
            String preferenceId,
            String initPoint,
            String sandboxInitPoint) {
    }

    record PaymentInfo(
            Long paymentId,
            String status,
            String statusDetail,
            String externalReference,
            BigDecimal transactionAmount) {
    }
}
