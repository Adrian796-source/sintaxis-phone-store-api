package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.service.MercadoPagoService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SimulatedMercadoPagoControllerProfileTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(MercadoPagoService.class, () -> mock(MercadoPagoService.class))
            .withUserConfiguration(SimulatedMercadoPagoController.class);

    @Test
    void controllerIsRegisteredOnlyInDevWithSimulationEnabled() {
        runner.withPropertyValues("mercadopago.simulation.enabled=true")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("dev"))
                .run(context -> assertThat(context)
                        .hasSingleBean(SimulatedMercadoPagoController.class));
    }

    @Test
    void controllerIsDisabledWhenSimulationPropertyIsFalse() {
        runner.withPropertyValues("mercadopago.simulation.enabled=false")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("dev"))
                .run(context -> assertThat(context)
                        .doesNotHaveBean(SimulatedMercadoPagoController.class));
    }

    @Test
    void controllerIsDisabledInDockerAndProdProfiles() {
        runner.withPropertyValues("mercadopago.simulation.enabled=true")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("docker"))
                .run(context -> assertThat(context)
                        .doesNotHaveBean(SimulatedMercadoPagoController.class));
        runner.withPropertyValues("mercadopago.simulation.enabled=true")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .run(context -> assertThat(context)
                        .doesNotHaveBean(SimulatedMercadoPagoController.class));
    }

    @Test
    void controllerDeclaresDevProfileAndPropertyGateAnnotations() {
        Profile profile = SimulatedMercadoPagoController.class.getAnnotation(Profile.class);
        ConditionalOnProperty conditional =
                SimulatedMercadoPagoController.class.getAnnotation(ConditionalOnProperty.class);

        assertThat(profile).isNotNull();
        assertThat(profile.value()).anyMatch(expression -> expression.contains("dev")
                && expression.contains("!docker")
                && expression.contains("!prod"));
        assertThat(conditional).isNotNull();
        assertThat(conditional.name()).containsExactly("mercadopago.simulation.enabled");
        assertThat(conditional.havingValue()).isEqualTo("true");
    }
}
