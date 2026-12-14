package com.adrian.sintaxis.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Límites configurables de rate limiting para endpoints de autenticación.
 * Los valores por defecto corresponden a las políticas de seguridad base:
 * login 10/min por IP y forgot-password 3/hora por email.
 */
@Component
@ConfigurationProperties(prefix = "app.security.rate-limit")
public class AuthRateLimitProperties {

    private Limit login = new Limit(10, Duration.ofMinutes(1));
    private Limit forgotPassword = new Limit(3, Duration.ofHours(1));

    public Limit getLogin() {
        return login;
    }

    public void setLogin(Limit login) {
        this.login = login;
    }

    public Limit getForgotPassword() {
        return forgotPassword;
    }

    public void setForgotPassword(Limit forgotPassword) {
        this.forgotPassword = forgotPassword;
    }

    public static class Limit {

        private long capacity;
        private Duration window;

        public Limit() {
        }

        public Limit(long capacity, Duration window) {
            this.capacity = capacity;
            this.window = window;
        }

        public long getCapacity() {
            return capacity;
        }

        public void setCapacity(long capacity) {
            this.capacity = capacity;
        }

        public Duration getWindow() {
            return window;
        }

        public void setWindow(Duration window) {
            this.window = window;
        }
    }
}
