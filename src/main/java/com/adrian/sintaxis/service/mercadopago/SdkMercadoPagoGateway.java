package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.mercadopago.MercadoPagoConfig;
import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.PreferenceBackUrlsRequest;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceItemRequest;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
public class SdkMercadoPagoGateway implements MercadoPagoGateway {

    @Value("${mercadopago.access.token:}")
    private String accessToken;

    @Value("${mercadopago.simulation.enabled:false}")
    private boolean simulationEnabled;

    @Value("${mercadopago.public.url:}")
    private String publicUrl;

    @Value("${mercadopago.frontend.base-url:http://localhost:8080}")
    private String frontendBaseUrl;

    private static final String IDEMPOTENCY_HEADER = "X-Idempotency-Key";

    @Override
    public PreferenceResult crearPreferencia(PreferenceCommand command) {
        if (simulationEnabled) {
            String baseUrl = resolverUrlPublica();
            String url = baseUrl + "/simulated-checkout.html?venta=" + command.idVenta();
            return new PreferenceResult("SIM-PREF-" + command.idVenta(), url, url);
        }

        configurarSdk();

        try {
            List<PreferenceItemRequest> items = command.items().stream()
                    .map(item -> PreferenceItemRequest.builder()
                            .id(item.id())
                            .title(item.title())
                            .quantity(item.quantity())
                            .currencyId(item.currencyId())
                            .unitPrice(item.unitPrice())
                            .build())
                    .toList();

            PreferenceBackUrlsRequest backUrls = PreferenceBackUrlsRequest.builder()
                    .success(command.successUrl())
                    .pending(command.pendingUrl())
                    .failure(command.failureUrl())
                    .build();

            PreferenceRequest request = PreferenceRequest.builder()
                    .items(items)
                    .externalReference(command.externalReference())
                    .notificationUrl(command.notificationUrl())
                    .statementDescriptor(command.statementDescriptor())
                    .backUrls(backUrls)
                    .autoReturn("approved")
                    .build();

            Preference preference = crearPreferenceClient()
                    .create(request, construirOpcionesPreferencia(command));
            return new PreferenceResult(
                    preference.getId(),
                    preference.getInitPoint(),
                    preference.getSandboxInitPoint());
        } catch (MPException | MPApiException ex) {
            throw new MercadoPagoIntegrationException(
                    "No se pudo crear la preferencia de pago en Mercado Pago", ex);
        }
    }

    @Override
    public PaymentInfo obtenerPago(Long paymentId) {
        configurarSdk();

        try {
            Payment payment = new PaymentClient().get(paymentId);
            BigDecimal amount = payment.getTransactionAmount();
            return new PaymentInfo(
                    payment.getId(),
                    payment.getStatus(),
                    payment.getStatusDetail(),
                    payment.getExternalReference(),
                    amount);
        } catch (MPException | MPApiException ex) {
            throw new MercadoPagoIntegrationException(
                    "No se pudo consultar el pago en Mercado Pago", ex);
        }
    }

    protected PreferenceClient crearPreferenceClient() {
        return new PreferenceClient();
    }

    MPRequestOptions construirOpcionesPreferencia(PreferenceCommand command) {
        return MPRequestOptions.builder()
                .customHeaders(Map.of(IDEMPOTENCY_HEADER, claveIdempotencia(command)))
                .build();
    }

    static String claveIdempotencia(PreferenceCommand command) {
        return "sintaxis-venta-" + command.idVenta();
    }

    private String resolverUrlPublica() {
        String base = StringUtils.hasText(publicUrl) ? publicUrl : frontendBaseUrl;
        if (!StringUtils.hasText(base)) {
            throw new MercadoPagoIntegrationException(
                    "Mercado Pago no está configurado: falta MP_PUBLIC_URL");
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private void configurarSdk() {
        if (!StringUtils.hasText(accessToken)) {
            throw new MercadoPagoIntegrationException(
                    "Mercado Pago no está configurado: falta MP_ACCESS_TOKEN");
        }
        MercadoPagoConfig.setAccessToken(accessToken);
    }
}
