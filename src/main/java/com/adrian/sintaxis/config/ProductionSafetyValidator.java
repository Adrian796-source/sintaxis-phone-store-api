package com.adrian.sintaxis.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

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
    }
}
