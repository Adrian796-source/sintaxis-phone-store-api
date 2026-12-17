package com.adrian.sintaxis.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guardia de arranque que impide cruzar entornos de base de datos.
 *
 * <p>Reglas:</p>
 * <ul>
 *   <li><b>dev</b>: debe correr en el host (no dentro de Docker) y conectar
 *       exclusivamente a <code>localhost</code>/<code>127.0.0.1</code>. Si se
 *       detecta Docker o un host distinto, el arranque falla.</li>
 *   <li><b>docker</b>: debe conectar exclusivamente al servicio
 *       <code>postgres</code>. Si apunta a <code>localhost</code> (u otro host),
 *       el arranque falla.</li>
 *   <li>Si <code>dev</code> y <code>docker</code> están activos a la vez, falla.</li>
 * </ul>
 *
 * <p>Esto resuelve la ambigüedad que producía "clientes borrados que reaparecen",
 * "ediciones que no persisten" y "no hay Cliente activo" en el checkout: cada
 * perfil queda atado de forma incondicional a su propia base.</p>
 */
@Component
@Profile({"dev", "docker"})
public class EnvironmentGuard implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(EnvironmentGuard.class);

    private static final Pattern JDBC_HOST_PATTERN =
            Pattern.compile("jdbc:[a-zA-Z0-9]+://([^:/?#]+)");

    private final Environment environment;
    private final String datasourceUrl;

    public EnvironmentGuard(Environment environment,
                            @Value("${spring.datasource.url:}") String datasourceUrl) {
        this.environment = environment;
        this.datasourceUrl = datasourceUrl;
    }

    @Override
    public void afterPropertiesSet() {
        // Los tests corren sobre H2 y jamás conectan a PostgreSQL real; algunos
        // activan `dev` solo para registrar el controlador de simulación de
        // Mercado Pago. En ese caso el guard de entornos no aplica.
        if (environment.acceptsProfiles(Profiles.of("test"))) {
            return;
        }

        boolean dev = environment.acceptsProfiles(Profiles.of("dev"));
        boolean docker = environment.acceptsProfiles(Profiles.of("docker"));

        if (dev && docker) {
            throw new IllegalStateException(
                    "Perfiles 'dev' y 'docker' activos a la vez: solo puede ejecutarse "
                            + "UNA instancia (local o contenedor). Elegí un único perfil.");
        }

        String host = extractHost(datasourceUrl);
        boolean insideDocker = isInsideDocker();

        if (dev) {
            guardDev(host, insideDocker);
        } else if (docker) {
            guardDocker(host, insideDocker);
        }
    }

    private void guardDev(String host, boolean insideDocker) {
        if (insideDocker) {
            throw new IllegalStateException(
                    "El perfil 'dev' está corriendo dentro de un contenedor Docker. "
                            + "Dev debe ejecutarse en el host contra el PostgreSQL local "
                            + "(localhost:5432). Usá el perfil 'docker' para contenedores.");
        }
        if (!isLocalHost(host)) {
            throw new IllegalStateException(
                    "El perfil 'dev' debe conectar a localhost (PostgreSQL local), pero el "
                            + "datasource apunta a '" + host + "'. No uses el hostname 'postgres' "
                            + "de Docker en desarrollo local. Revisá application-dev.properties.");
        }
        log.info("EnvironmentGuard: perfil 'dev' verificado (host '{}', fuera de Docker).", host);
    }

    private void guardDocker(String host, boolean insideDocker) {
        if (isLocalHost(host)) {
            throw new IllegalStateException(
                    "El perfil 'docker' está apuntando a 'localhost', pero dentro del "
                            + "contenedor localhost es el propio contenedor, no el host. "
                            + "Docker debe conectar al servicio 'postgres'. Revisá "
                            + "application-docker.properties.");
        }
        if (!"postgres".equals(host)) {
            throw new IllegalStateException(
                    "El perfil 'docker' debe conectar al servicio 'postgres', pero el "
                            + "datasource apunta a '" + host + "'. Revisá "
                            + "application-docker.properties.");
        }
        if (!insideDocker) {
            log.warn("EnvironmentGuard: perfil 'docker' activo pero no se detectó un entorno "
                    + "de contenedor; verificá que 'postgres' resuelva al servicio de Docker.");
        }
        log.info("EnvironmentGuard: perfil 'docker' verificado (host 'postgres').");
    }

    static String extractHost(String datasourceUrl) {
        if (datasourceUrl == null || datasourceUrl.isBlank()) {
            return "";
        }
        Matcher matcher = JDBC_HOST_PATTERN.matcher(datasourceUrl.trim());
        if (matcher.find()) {
            return matcher.group(1).toLowerCase(Locale.ROOT);
        }
        return "";
    }

    private static boolean isLocalHost(String host) {
        return "localhost".equals(host) || "127.0.0.1".equals(host);
    }

    static boolean isInsideDocker() {
        // Señal clásica de Docker en la mayoría de los runtimes.
        if (Files.exists(Path.of("/.dockerenv"))) {
            return true;
        }
        // Variables de entorno que algunos runtimes exponen.
        if (hasValue(System.getenv("DOCKER"))
                || hasValue(System.getenv("container"))
                || hasValue(System.getenv("KUBERNETES_SERVICE_HOST"))) {
            return true;
        }
        // Heurística por cgroup (v1/v2): contiene "docker" o "containerd".
        try {
            String cgroup = Files.readString(Path.of("/proc/1/cgroup"));
            if (cgroup.contains("docker") || cgroup.contains("containerd")) {
                return true;
            }
        } catch (Exception ignored) {
            // No hay /proc/1/cgroup legible; continuar con el resto de señales.
        }
        return false;
    }

    private static boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }
}
