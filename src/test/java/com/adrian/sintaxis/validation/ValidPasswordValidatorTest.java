package com.adrian.sintaxis.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.adrian.sintaxis.dto.CambiarPasswordDTO;
import com.adrian.sintaxis.dto.ResetPasswordDTO;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifica la política de fortaleza de contraseña aplicada en los DTO de
 * cambio y restablecimiento de contraseña (mínimo 8 caracteres + mayúscula +
 * minúscula + número). Se usa un validador Bean Validation real (sin mocks).
 */
class ValidPasswordValidatorTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    void shouldAcceptStrongPassword() {
        assertThat(validator.validate(cambiar("ClaveSegura1"))).isEmpty();
        assertThat(validator.validate(reset("ClaveSegura1"))).isEmpty();
    }

    @Test
    void shouldRejectPasswordShorterThanEightCharacters() {
        // 7 caracteres, con mayúscula, minúscula y número: sigue siendo débil por longitud.
        assertThat(validator.validate(cambiar("Abcdef1"))).isNotEmpty();
        assertThat(validator.validate(reset("Abcdef1"))).isNotEmpty();
    }

    @Test
    void shouldRejectPasswordWithoutUppercase() {
        assertThat(validator.validate(cambiar("abcdefg1"))).isNotEmpty();
    }

    @Test
    void shouldRejectPasswordWithoutLowercase() {
        assertThat(validator.validate(cambiar("ABCDEFG1"))).isNotEmpty();
    }

    @Test
    void shouldRejectPasswordWithoutDigit() {
        assertThat(validator.validate(cambiar("Abcdefgh"))).isNotEmpty();
    }

    @Test
    void shouldRejectAllLowercaseNoComplexityPassword() {
        // El caso reportado en la auditoría: 6 caracteres, sin complejidad.
        assertThat(validator.validate(cambiar("abcdef"))).isNotEmpty();
        assertThat(validator.validate(reset("abcdef"))).isNotEmpty();
    }

    private CambiarPasswordDTO cambiar(String passwordNueva) {
        CambiarPasswordDTO dto = new CambiarPasswordDTO();
        dto.setPasswordActual("PasswordActual1");
        dto.setPasswordNueva(passwordNueva);
        return dto;
    }

    private ResetPasswordDTO reset(String passwordNueva) {
        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setEmail("cliente@test.com");
        dto.setToken("ab".repeat(32));
        dto.setPasswordNueva(passwordNueva);
        return dto;
    }
}
