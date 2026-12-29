package com.adrian.sintaxis.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Locale;

/**
 * Falla el arranque si el perfil de producción no está correctamente
 * configurado para cobrar pagos reales de Mercado Pago (fail-fast).
 *
 * <p>En producción no se puede arrancar ni con la simulación habilitada ni con
 * credenciales/secreto/URL de notificación ausentes: de lo contrario la tienda
 * podría aprobar ventas sin cobrarlas o ignorar confirmaciones de pago. En
 * {@code dev}, {@code docker} y {@code test} este validador no se registra
 * (perfil {@code prod}); esos entornos conservan el comportamiento
 * fail-closed en runtime (el gateway lanza al faltar token y el validador de
 * firma responde 401 al faltar secreto).</p>
 */
@Component
@Profile("prod")
public class ProductionSafetyValidator implements InitializingBean {

    @Value("${mercadopago.simulation.enabled:false}")
    private boolean simulationEnabled;

    @Value("${mercadopago.access.token:}")
    private String accessToken;

    @Value("${mercadopago.webhook.secret:}")
    private String webhookSecret;

    @Value("${mercadopago.notification.url:}")
    private String notificationUrl;

    @Value("${mercadopago.back.url:}")
    private String backUrl;

    @Value("${mercadopago.public.url:}")
    private String publicUrl;

    @Override
    public void afterPropertiesSet() {
        if (simulationEnabled) {
            throw new IllegalStateException(
                    "MP_SIMULATION_ENABLED no puede estar activo con el perfil 'prod'. "
                            + "Deshabilitá la simulación y usá Checkout Pro real.");
        }
        if (!StringUtils.hasText(accessToken)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige MP_ACCESS_TOKEN configurado. "
                            + "Sin credenciales reales de Mercado Pago la aplicación no debe arrancar.");
        }
        if (!StringUtils.hasText(webhookSecret)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige MP_WEBHOOK_SECRET configurado. "
                            + "Sin el secreto del webhook no se pueden validar las notificaciones de pago.");
        }
        if (!StringUtils.hasText(notificationUrl)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige MP_NOTIFICATION_URL configurado. "
                            + "Sin la URL de notificación Mercado Pago no puede confirmar los pagos.");
        }
        validarUrlHttpsPublica("MP_NOTIFICATION_URL", notificationUrl);
        if (!StringUtils.hasText(backUrl)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige MP_BACK_URL configurado con una URL HTTPS pública.");
        }
        validarUrlHttpsPublica("MP_BACK_URL", backUrl);
        if (!StringUtils.hasText(publicUrl)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige MP_PUBLIC_URL configurado con una URL HTTPS pública.");
        }
        validarUrlHttpsPublica("MP_PUBLIC_URL", publicUrl);
    }

    private void validarUrlHttpsPublica(String variable, String valor) {
        URI uri;
        try {
            uri = URI.create(valor.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige " + variable + " con una URL HTTPS válida.");
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (!"https".equals(scheme == null ? null : scheme.toLowerCase(Locale.ROOT))
                || !StringUtils.hasText(host)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige " + variable + " con una URL HTTPS pública válida.");
        }
        String hostNormalizado = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(hostNormalizado)
                || "127.0.0.1".equals(hostNormalizado)
                || "::1".equals(hostNormalizado)) {
            throw new IllegalStateException(
                    "El perfil 'prod' exige " + variable + " con un host público (no localhost).");
        }
    }
}
