package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.resources.preference.Preference;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ActiveProfiles("test")
class SdkMercadoPagoGatewayTest {

    @Test
    void crearPreferencia_ShouldFailClosedWithoutAccessToken() {
        SdkMercadoPagoGateway gateway = new SdkMercadoPagoGateway();
        ReflectionTestUtils.setField(gateway, "accessToken", "");
        ReflectionTestUtils.setField(gateway, "simulationEnabled", false);

        MercadoPagoGateway.PreferenceCommand command = command();
        assertThatThrownBy(() -> gateway.crearPreferencia(command))
                .isInstanceOf(MercadoPagoIntegrationException.class)
                .hasMessageContaining("MP_ACCESS_TOKEN");
    }

    @Test
    void crearPreferencia_ShouldReturnLocalCheckoutWhenSimulationIsEnabled() {
        SdkMercadoPagoGateway gateway = new SdkMercadoPagoGateway();
        ReflectionTestUtils.setField(gateway, "accessToken", "");
        ReflectionTestUtils.setField(gateway, "simulationEnabled", true);
        ReflectionTestUtils.setField(gateway, "frontendBaseUrl", "http://localhost:8080");

        MercadoPagoGateway.PreferenceResult result = gateway.crearPreferencia(command());

        assertThat(result.preferenceId()).isEqualTo("SIM-PREF-1");
        assertThat(result.initPoint())
                .isEqualTo("http://localhost:8080/simulated-checkout.html?venta=1");
    }

    @Test
    void crearPreferencia_ShouldSendDeterministicIdempotencyKeyPerSale() throws Exception {
        String key = "sintaxis-venta-1";

        PreferenceClient client = mock(PreferenceClient.class);
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-1");
        when(preference.getInitPoint()).thenReturn("https://prod.checkout");
        when(preference.getSandboxInitPoint()).thenReturn("https://sandbox.checkout");

        List<MPRequestOptions> opciones = new ArrayList<>();
        when(client.create(any(PreferenceRequest.class), any(MPRequestOptions.class)))
                .thenAnswer(invocation -> {
                    opciones.add(invocation.getArgument(1));
                    return preference;
                });

        SdkMercadoPagoGateway gatewayConCliente = new SdkMercadoPagoGateway() {
            @Override
            protected PreferenceClient crearPreferenceClient() {
                return client;
            }
        };
        ReflectionTestUtils.setField(gatewayConCliente, "accessToken", "TEST-token");
        ReflectionTestUtils.setField(gatewayConCliente, "simulationEnabled", false);

        MercadoPagoGateway.PreferenceCommand command = command();
        gatewayConCliente.crearPreferencia(command);
        gatewayConCliente.crearPreferencia(command);

        assertThat(opciones).hasSize(2);
        assertThat(opciones.get(0).getCustomHeaders())
                .containsEntry("X-Idempotency-Key", key);
        assertThat(opciones.get(1).getCustomHeaders())
                .containsEntry("X-Idempotency-Key", key);
        assertThat(opciones.get(0).getCustomHeaders().get("X-Idempotency-Key"))
                .isEqualTo(opciones.get(1).getCustomHeaders().get("X-Idempotency-Key"));
    }

    private MercadoPagoGateway.PreferenceCommand command() {
        return new MercadoPagoGateway.PreferenceCommand(
                1L,
                "SINTAXIS-1",
                "https://tienda.example/api/webhooks/mercadopago",
                "https://tienda.example/success",
                "https://tienda.example/pending",
                "https://tienda.example/failure",
                "SINTAXIS",
                List.of(new MercadoPagoGateway.PreferenceItem(
                        "1", "Producto", 1, new BigDecimal("100.00"), "ARS")));
    }
}
