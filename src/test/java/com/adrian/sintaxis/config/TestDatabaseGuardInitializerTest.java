package com.adrian.sintaxis.config;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba real (sin mocks del flujo) del guard que impide que cualquier test
 * apunte a PostgreSQL de desarrollo.
 */
class TestDatabaseGuardInitializerTest {

    private final TestDatabaseGuardInitializer initializer = new TestDatabaseGuardInitializer();

    @Test
    void allowsInMemoryH2() {
        GenericApplicationContext context = contextWithUrl("jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1");

        assertThatCode(() -> initializer.initialize(context)).doesNotThrowAnyException();
    }

    @Test
    void blocksLocalPostgresDevDatabase() {
        GenericApplicationContext context = contextWithUrl(
                "jdbc:postgresql://localhost:5432/sintaxisdb_dev?sslmode=disable");

        assertThatThrownBy(() -> initializer.initialize(context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sintaxisdb_dev")
                .hasMessageContaining("jdbc:h2:");
    }

    @Test
    void ignoresContextsWithoutDatasource() {
        GenericApplicationContext context = new GenericApplicationContext();
        context.setEnvironment(new MockEnvironment());

        assertThatCode(() -> initializer.initialize(context)).doesNotThrowAnyException();
    }

    private GenericApplicationContext contextWithUrl(String url) {
        GenericApplicationContext context = new GenericApplicationContext();
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("spring.datasource.url", url);
        context.setEnvironment(environment);
        return context;
    }

    @Test
    void h2PrefixIsTheOnlyAcceptedScheme() {
        assertThat(TestDatabaseGuardInitializer.H2_URL_PREFIX).isEqualTo("jdbc:h2:");
    }
}
