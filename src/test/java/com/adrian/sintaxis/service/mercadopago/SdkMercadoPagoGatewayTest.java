package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.MercadoPagoIntegrationException;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
class SdkMercadoPagoGatewayTest {

    @Test
    void crearPreferencia_ShouldFailClosedWithoutAccessToken() {
        SdkMercadoPagoGateway gateway = new SdkMercadoPagoGateway();
        ReflectionTestUtils.setField(gateway, "accessToken", "");

        MercadoPagoGateway.PreferenceCommand command = new MercadoPagoGateway.PreferenceCommand(
                1L,
                "SINTAXIS-1",
                "https://tienda.example/api/webhooks/mercadopago",
                "https://tienda.example/success",
                "https://tienda.example/pending",
                "https://tienda.example/failure",
                "SINTAXIS",
                List.of(new MercadoPagoGateway.PreferenceItem(
                        "1", "Producto", 1, new BigDecimal("100.00"), "ARS")));

        assertThatThrownBy(() -> gateway.crearPreferencia(command))
                .isInstanceOf(MercadoPagoIntegrationException.class)
                .hasMessageContaining("MP_ACCESS_TOKEN");
    }
}
