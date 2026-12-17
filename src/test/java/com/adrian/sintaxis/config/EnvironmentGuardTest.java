package com.adrian.sintaxis.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * Verifica que {@link EnvironmentGuard} impida cruzar entornos dev/docker.
 * Pruebas deterministas sobre el host del datasource y sobre la combinación
 * de perfiles (la detección real de Docker se valida por separado vía
 * {@link EnvironmentGuard#isInsideDocker()} cuando el entorno lo permite).
 */
class EnvironmentGuardTest {

    private static final String DEV_URL =
            "jdbc:postgresql://localhost:5432/sintaxisdb_dev?sslmode=disable";
    private static final String DOCKER_URL =
            "jdbc:postgresql://postgres:5432/sintaxisdb_docker?sslmode=disable";

    @Test
    void extractHost_parsesLocalhost() {
        assertThat(EnvironmentGuard.extractHost(DEV_URL)).isEqualTo("localhost");
    }

    @Test
    void extractHost_parsesDockerService() {
        assertThat(EnvironmentGuard.extractHost(DOCKER_URL)).isEqualTo("postgres");
    }

    @Test
    void extractHost_returnsEmptyWhenNoUrl() {
        assertThat(EnvironmentGuard.extractHost("")).isEmpty();
        assertThat(EnvironmentGuard.extractHost(null)).isEmpty();
        assertThat(EnvironmentGuard.extractHost("sin-jdbc-url")).isEmpty();
    }

    @Test
    void dev_withLocalhostHost_doesNotFail() {
        EnvironmentGuard guard = guard("dev", DEV_URL);
        assertThatNoException().isThrownBy(guard::afterPropertiesSet);
    }

    @Test
    void dev_withDockerHost_failsFast() {
        EnvironmentGuard guard = guard("dev", DOCKER_URL);
        assertThatIllegalStateException()
                .isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("'dev'")
                .withMessageContaining("localhost");
    }

    @Test
    void dev_withArbitraryHost_failsFast() {
        EnvironmentGuard guard = guard("dev", "jdbc:postgresql://db.example.com:5432/x?sslmode=disable");
        assertThatIllegalStateException()
                .isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("localhost");
    }

    @Test
    void docker_withPostgresHost_doesNotFail() {
        EnvironmentGuard guard = guard("docker", DOCKER_URL);
        assertThatNoException().isThrownBy(guard::afterPropertiesSet);
    }

    @Test
    void docker_withLocalhostHost_failsFast() {
        EnvironmentGuard guard = guard("docker", DEV_URL);
        assertThatIllegalStateException()
                .isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("'docker'")
                .withMessageContaining("postgres");
    }

    @Test
    void docker_withArbitraryHost_failsFast() {
        EnvironmentGuard guard = guard("docker", "jdbc:postgresql://db.example.com:5432/x?sslmode=disable");
        assertThatIllegalStateException()
                .isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("postgres");
    }

    @Test
    void devAndDockerTogether_failsFast() {
        EnvironmentGuard guard = guard(new String[]{"dev", "docker"}, DEV_URL);
        assertThatIllegalStateException()
                .isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("dev")
                .withMessageContaining("docker");
    }

    @Test
    void testProfile_skipsEnforcement_evenWithDevActive() {
        // Los tests activan `dev` solo para el controlador de simulación; nunca
        // conectan a PostgreSQL, por lo que el guard no debe fallar.
        EnvironmentGuard guard = guard(new String[]{"test", "dev"}, "jdbc:h2:mem:simulatedflow;DB_CLOSE_DELAY=-1");
        assertThatNoException().isThrownBy(guard::afterPropertiesSet);
    }

    private static EnvironmentGuard guard(String profile, String url) {
        return guard(new String[]{profile}, url);
    }

    private static EnvironmentGuard guard(String[] profiles, String url) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        return new EnvironmentGuard(env, url);
    }
}
