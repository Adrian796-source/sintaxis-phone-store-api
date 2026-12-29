package com.adrian.sintaxis.service.mercadopago;

import com.adrian.sintaxis.exception.FirmaWebhookInvalidaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
class SdkMercadoPagoSignatureValidatorTest {

    private static final String SECRET = "secreto-webhook-de-test";

    private SdkMercadoPagoSignatureValidator validator;

    @BeforeEach
    void setUp() {
        validator = new SdkMercadoPagoSignatureValidator();
        ReflectionTestUtils.setField(validator, "webhookSecret", SECRET);
    }

    @Test
    void validar_ShouldAcceptValidHmacSignature() throws Exception {
        String dataId = "555";
        String requestId = "req-123";
        String ts = String.valueOf(System.currentTimeMillis() / 1000);
        String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";";
        String signature = "ts=" + ts + ",v1=" + hmac(manifest);

        assertThatCode(() -> validator.validar(signature, requestId, dataId))
                .doesNotThrowAnyException();
    }

    @Test
    void validar_ShouldRejectTamperedSignatureWithCurrentTimestamp() throws Exception {
        String dataId = "555";
        String requestId = "req-123";
        String ts = String.valueOf(System.currentTimeMillis() / 1000);
        String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";";
        String firmaMala = "ts=" + ts + ",v1=" + hmac("otro-" + manifest);

        assertThatThrownBy(() -> validator.validar(firmaMala, requestId, dataId))
                .isInstanceOf(FirmaWebhookInvalidaException.class);
    }

    @Test
    void validar_ShouldRejectExpiredSignatureOutsideTolerance() throws Exception {
        String dataId = "555";
        String requestId = "req-123";
        String ts = String.valueOf((System.currentTimeMillis() / 1000) - 600);
        String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";";
        String signature = "ts=" + ts + ",v1=" + hmac(manifest);

        assertThatThrownBy(() -> validator.validar(signature, requestId, dataId))
                .isInstanceOf(FirmaWebhookInvalidaException.class);
    }

    @Test
    void validar_ShouldFailClosedWithoutSecret() {
        ReflectionTestUtils.setField(validator, "webhookSecret", "");

        assertThatThrownBy(() -> validator.validar(
                "ts=1710000000,v1=hash", "req-123", "555"))
                .isInstanceOf(FirmaWebhookInvalidaException.class);
    }

    private String hmac(String manifest) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
    }
}
