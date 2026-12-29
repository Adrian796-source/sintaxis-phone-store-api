package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.adrian.sintaxis.model.MercadoPagoWebhookEvent;
import com.adrian.sintaxis.repository.MercadoPagoWebhookEventRepository;
import com.adrian.sintaxis.service.IVentaService;
import com.adrian.sintaxis.service.MercadoPagoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class MercadoPagoWebhookService {

    private static final ZoneId ZONE_ID = ZoneId.of("America/Argentina/Buenos_Aires");

    private final MercadoPagoSignatureValidator signatureValidator;
    private final MercadoPagoGateway mercadoPagoGateway;
    private final IVentaService ventaService;
    private final MercadoPagoWebhookEventRepository webhookEventRepository;

    /**
     * Procesa una notificación firmada. No se envuelve todo en una única
     * transacción para que un duplicado concurrente (choque contra la clave
     * única de idempotencia) no marque rollback-only la transacción que aplica
     * el pago. La aplicación del pago en sí mantiene su propia transacción con
     * bloqueo pesimista e idempotencia.
     */
    public void procesarNotificacion(String xSignature, String xRequestId,
                                     String dataId, String tipo) {
        // La firma se valida siempre antes de leer o confiar en cualquier dato.
        signatureValidator.validar(xSignature, xRequestId, dataId);

        if (!esNotificacionDePago(tipo)) {
            // Otros tópicos (por ejemplo, merchant_order) se aceptan sin procesar.
            return;
        }

        Long paymentId = parsearId(dataId);
        String dataIdClave = String.valueOf(paymentId);
        String tipoClave = normalizarTipo(tipo);

        MercadoPagoGateway.PaymentInfo payment = mercadoPagoGateway.obtenerPago(paymentId);
        String estadoClave = normalizarEstado(payment.status());

        // Deduplicación por (data.id + type + mp_status): un reintento exacto
        // del mismo resultado se ignora sin volver a aplicar la máquina de
        // estados. Un cambio de estado (p. ej. pending -> approved) sí es un
        // evento nuevo y se procesa.
        if (webhookEventRepository
                .existsByDataIdAndTipoAndMpStatus(dataIdClave, tipoClave, estadoClave)) {
            log.info("Webhook duplicado de Mercado Pago ignorado: data.id={}, type={}, status={}",
                    dataIdClave, tipoClave, estadoClave);
            return;
        }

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

        registrarEventoProcesado(dataIdClave, tipoClave, estadoClave);
    }

    private void registrarEventoProcesado(String dataId, String tipo, String mpStatus) {
        MercadoPagoWebhookEvent evento = new MercadoPagoWebhookEvent();
        evento.setDataId(dataId);
        evento.setTipo(tipo);
        evento.setMpStatus(mpStatus);
        evento.setRecibidoEn(LocalDateTime.now(ZONE_ID));
        try {
            webhookEventRepository.saveAndFlush(evento);
        } catch (DataIntegrityViolationException ex) {
            // Otra entrega concurrente del mismo webhook ya quedó registrada.
            // El pago ya fue aplicado de forma idempotente y esta transacción
            // de registro es independiente, así que se responde 200 sin error.
            log.info("Webhook concurrente de Mercado Pago ya registrado: data.id={}, type={}, status={}",
                    dataId, tipo, mpStatus);
        }
    }

    private boolean esNotificacionDePago(String tipo) {
        if (!StringUtils.hasText(tipo)) {
            return false;
        }
        String normalizado = tipo.toLowerCase(Locale.ROOT);
        return normalizado.contains("payment") || normalizado.contains("pago");
    }

    private String normalizarTipo(String tipo) {
        return tipo == null ? "" : tipo.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizarEstado(String status) {
        return status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
    }

    private Long parsearId(String dataId) {
        try {
            return Long.valueOf(dataId);
        } catch (NumberFormatException ex) {
            throw new MercadoPagoIntegrationException("data.id de Mercado Pago inválido", ex);
        }
    }
}
