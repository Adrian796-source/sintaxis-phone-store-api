package com.adrian.sintaxis.config;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * Verifica el fail-fast de {@link ProductionSafetyValidator} en el perfil
 * {@code prod}: no debe arrancar con simulación habilitada ni con credenciales,
 * secreto de webhook o URL de notificación ausentes. En dev/docker/test el
 * validador no se registra (está gateado por {@code @Profile("prod")}), por lo
 * que esos entornos arrancan y conservan su comportamiento fail-closed en
 * runtime.
 */
class ProductionSafetyValidatorTest {

    @Test
    void prod_withSimulationEnabled_failsFast() {
        ProductionSafetyValidator validator = validator(true, "APP_USR-token", "secreto", "https://x/api/webhooks/mercadopago");

        assertThatIllegalStateException()
                .isThrownBy(validator::afterPropertiesSet)
                .withMessageContaining("MP_SIMULATION_ENABLED");
    }

    @Test
    void prod_withMissingAccessToken_failsFast() {
        ProductionSafetyValidator validator = validator(false, "", "secreto", "https://x/api/webhooks/mercadopago");

        assertThatIllegalStateException()
                .isThrownBy(validator::afterPropertiesSet)
                .withMessageContaining("MP_ACCESS_TOKEN");
    }

    @Test
    void prod_withMissingWebhookSecret_failsFast() {
        ProductionSafetyValidator validator = validator(false, "APP_USR-token", "  ", "https://x/api/webhooks/mercadopago");

        assertThatIllegalStateException()
                .isThrownBy(validator::afterPropertiesSet)
                .withMessageContaining("MP_WEBHOOK_SECRET");
    }

    @Test
    void prod_withMissingNotificationUrl_failsFast() {
        ProductionSafetyValidator validator = validator(false, "APP_USR-token", "secreto", "");

        assertThatIllegalStateException()
                .isThrownBy(validator::afterPropertiesSet)
                .withMessageContaining("MP_NOTIFICATION_URL");
    }

    @Test
    void prod_withFullCredentials_doesNotFail() {
        ProductionSafetyValidator validator = validator(
                false, "APP_USR-token", "secreto", "https://x/api/webhooks/mercadopago");

        assertThatNoException().isThrownBy(validator::afterPropertiesSet);
    }

    @Test
    void validator_IsGatedToProdProfileSoDevDockerAndTestBootUnchanged() {
        // En dev/docker/test el bean no se instancia, así que el arranque sigue
        // siendo posible sin credenciales (fail-closed en runtime). Se documenta
        // la intención: el validador solo aplica en el perfil "prod".
        Profile profile = ProductionSafetyValidator.class.getAnnotation(Profile.class);
        assertThat(profile).isNotNull();
        assertThat(profile.value()).containsExactly("prod");
    }

    private static ProductionSafetyValidator validator(
            boolean simulationEnabled, String accessToken, String webhookSecret, String notificationUrl) {
        ProductionSafetyValidator validator = new ProductionSafetyValidator();
        ReflectionTestUtils.setField(validator, "simulationEnabled", simulationEnabled);
        ReflectionTestUtils.setField(validator, "accessToken", accessToken);
        ReflectionTestUtils.setField(validator, "webhookSecret", webhookSecret);
        ReflectionTestUtils.setField(validator, "notificationUrl", notificationUrl);
        return validator;
    }
}
