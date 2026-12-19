package com.adrian.sintaxis.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guardia de seguridad: la suite nunca debe apuntar a PostgreSQL.
 * Si alguien cambia el perfil o el datasource de test, este test falla.
 */
@SpringBootTest
@ActiveProfiles("test")
class TestDatabaseIsolationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private DataSource dataSource;

    @Test
    void testsMustRunAgainstInMemoryH2() throws Exception {
        assertThat(environment.getActiveProfiles()).contains("test");

        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            assertThat(url).startsWith("jdbc:h2:mem:testdb");
            assertThat(url).doesNotContain("postgresql");
        }
    }

    @Test
    void testProfileMustDisableSqlScriptInitialization() {
        assertThat(environment.getProperty("spring.sql.init.mode")).isEqualTo("never");
    }

    @Test
    void globalDatabaseGuardMustBeRegisteredAndExecuted() {
        assertThat(TestDatabaseGuardInitializer.executed)
                .as("TestDatabaseGuardInitializer debe registrarse vía META-INF/spring.factories")
                .isTrue();
    }
}
