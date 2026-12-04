package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.adrian.sintaxis.service.IVentaService;
import com.adrian.sintaxis.service.MercadoPagoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class MercadoPagoWebhookService {

    private final MercadoPagoSignatureValidator signatureValidator;
    private final MercadoPagoGateway mercadoPagoGateway;
    private final IVentaService ventaService;

    @Transactional
    public void procesarNotificacion(String xSignature, String xRequestId,
                                     String dataId, String tipo) {
        // La firma se valida siempre antes de leer o confiar en cualquier dato.
        signatureValidator.validar(xSignature, xRequestId, dataId);

        if (!esNotificacionDePago(tipo)) {
            // Otros tópicos (por ejemplo, merchant_order) se aceptan sin procesar.
            return;
        }

        Long paymentId = parsearId(dataId);
        MercadoPagoGateway.PaymentInfo payment = mercadoPagoGateway.obtenerPago(paymentId);

        Long idVenta = MercadoPagoService.idVentaDesdeReferencia(payment.externalReference());
        if (idVenta == null) {
            throw new MercadoPagoIntegrationException(
                    "El pago no contiene una referencia externa de venta válida");
        }

        ventaService.aplicarResultadoPago(
                idVenta,
                payment.paymentId(),
                payment.status(),
                payment.statusDetail(),
                payment.transactionAmount());
    }

    private boolean esNotificacionDePago(String tipo) {
        if (!StringUtils.hasText(tipo)) {
            return false;
        }
        String normalizado = tipo.toLowerCase(Locale.ROOT);
        return normalizado.contains("payment") || normalizado.contains("pago");
    }

    private Long parsearId(String dataId) {
        try {
            return Long.valueOf(dataId);
        } catch (NumberFormatException ex) {
            throw new MercadoPagoIntegrationException("data.id de Mercado Pago inválido", ex);
        }
    }
}
