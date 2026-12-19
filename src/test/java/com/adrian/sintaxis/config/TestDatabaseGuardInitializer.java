package com.adrian.sintaxis.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/**
 * Guardia global de la suite de tests.
 *
 * <p>Se registra en {@code META-INF/spring.factories} (solo classpath de test)
 * para ejecutarse en TODO contexto Spring creado por los tests. Si el
 * datasource resuelto no es H2 en memoria, aborta el arranque del contexto
 * antes de abrir cualquier conexión. Así es imposible que un test escriba en
 * PostgreSQL de desarrollo ({@code sintaxisdb_dev}) aunque alguien active el
 * perfil {@code dev} o elimine el override de URL de un test.</p>
 */
public class TestDatabaseGuardInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String H2_URL_PREFIX = "jdbc:h2:";

    /** Marca de ejecución para verificar que el guard está realmente registrado. */
    static volatile boolean executed = false;

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        executed = true;
        Environment environment = applicationContext.getEnvironment();
        String url = environment.getProperty("spring.datasource.url");
        if (url == null || url.isBlank()) {
            return;
        }
        if (!url.startsWith(H2_URL_PREFIX)) {
            throw new IllegalStateException(
                    "Tests bloqueados: el datasource de test debe ser H2 en memoria (jdbc:h2:...), "
                            + "pero se resolvió '" + url + "'. Revisá los perfiles activos y "
                            + "application-test.yml. Los tests jamás deben apuntar a PostgreSQL.");
        }
    }
}
