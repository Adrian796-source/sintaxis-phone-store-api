package com.adrian.sintaxis.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Falla el arranque si el perfil de producción tiene configuraciones que
 * permitirían aprobar pagos sin cobrarlos.
 */
@Component
@Profile("prod")
public class ProductionSafetyValidator implements InitializingBean {

    @Value("${mercadopago.simulation.enabled:false}")
    private boolean simulationEnabled;

    @Override
    public void afterPropertiesSet() {
        if (simulationEnabled) {
            throw new IllegalStateException(
                    "MP_SIMULATION_ENABLED no puede estar activo con el perfil 'prod'. "
                            + "Deshabilitá la simulación y usá Checkout Pro real.");
        }
    }
}
