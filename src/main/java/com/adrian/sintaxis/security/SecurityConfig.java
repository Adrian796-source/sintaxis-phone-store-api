package com.adrian.sintaxis.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.util.Arrays;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    // Constantes para rutas de productos
    private static final String CELULARES_PATH = "/api/celulares/**";
    private static final String ACCESORIOS_PATH = "/api/accesorios/**";
    private static final String VENTAS_PATH = "/api/ventas/**";

    // 🔐 Constantes para roles con prefijo ROLE_
    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String ROLE_EMPLEADO = "ROLE_EMPLEADO";
    private static final String ROLE_CLIENTE = "ROLE_CLIENTE";

    // Política CSP aplicada en modo enforcing.
    private static final String CSP_POLICY =
            "default-src 'self'; "
                    + "script-src 'self'; "
                    + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                    + "img-src 'self' data: blob: https://images.unsplash.com https://encrypted-tbn0.gstatic.com https://encrypted-tbn1.gstatic.com https://encrypted-tbn2.gstatic.com https://encrypted-tbn3.gstatic.com; "
                    + "connect-src 'self'; "
                    + "font-src 'self' https://fonts.gstatic.com; "
                    + "object-src 'none'; "
                    + "base-uri 'self'; "
                    + "frame-ancestors 'none'";

    private final JwtAuthFilter jwtAuthFilter;
    private final UserDetailsServiceImpl userDetailsService;

    @Value("${app.cors.allowed-origins:http://localhost:8080}")
    private String allowedOrigins;

    // 🔴 CONFIGURACIÓN CORS CON MÁXIMA SEGURIDAD
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // 🔴 SOLO ORÍGENES ESPECÍFICOS Y CONOCIDOS (configurables por entorno)
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());

        // 🔴 SOLO MÉTODOS HTTP QUE REALMENTE USAS
        configuration.setAllowedMethods(Arrays.asList(
                "GET",
                "POST",
                "PUT",
                "DELETE",
                "PATCH",
                "OPTIONS"
        ));

        // 🔴 SOLO HEADERS NECESARIOS
        configuration.setAllowedHeaders(Arrays.asList(
                "Authorization",
                "Content-Type",
                "Accept",
                "Origin"
        ));

        // 🔴 EXPONER HEADERS AL CLIENTE (SOLO LOS NECESARIOS)
        configuration.setExposedHeaders(Arrays.asList(
                "Authorization"
        ));

        // 🔴 PERMITIR CREDENCIALES (IMPORTANTE PARA JWT)
        configuration.setAllowCredentials(true);

        // 🔴 TIEMPO DE CACHE PARA PREFLIGHT (1 hora)
        configuration.setMaxAge(3600L);

        // 🔴 APLICAR A TODAS LAS RUTAS
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);

        return source;
    }


    @Bean
    @SuppressWarnings("java:S4502")
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF desactivado porque la API es STATELESS y usa JWT en el header Authorization.
                // No se usan cookies de sesión, por lo que los ataques CSRF no aplican.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        // Sin token: 401 Unauthorized. Con token pero sin permisos: 403.
                        .authenticationEntryPoint((request, response, authException) ->
                                writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        "No autenticado. Iniciá sesión para continuar."))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeJsonError(response, HttpServletResponse.SC_FORBIDDEN,
                                        "No tenés permiso para acceder a este recurso")))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp
                                .policyDirectives(CSP_POLICY)))
                .authorizeHttpRequests(auth -> auth
                        // El dispatch interno de errores no debe reinterpretarse como falta de sesión.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Preflight CORS: no expone datos y debe resolverse antes de exigir JWT.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/", "/index.html", "/simulated-checkout.html",
                                "/*.css", "/*.js", "/static/**", "/css/**", "/js/**",
                                "/images/**", "/assets/**").permitAll()

                        // Endpoints públicos de Swagger/OpenAPI
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs/**", 
                                "/v3/api-docs.yaml", "/webjars/**", "/swagger-resources", "/swagger-resources/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/subcategorias/**").permitAll()
                        // Endpoints públicos de Auth e Imágenes
                        .requestMatchers("/api/auth/login", "/api/auth/register", "/api/auth/forgot-password", "/api/auth/reset-password", "/api/imagenes/**").permitAll()
                        // Webhook server-to-server: público, pero protegido por validación de firma x-signature.
                        .requestMatchers(HttpMethod.POST, "/api/webhooks/mercadopago").permitAll()
                        .requestMatchers("/api/auth/perfil", "/api/auth/cambiar-password").authenticated()
                        // Gestión de usuarios y asociación de clientes: solo ADMIN.
                        // La actualización de un usuario (/api/auth/usuarios/{id}) admite
                        // ADMIN/EMPLEADO o al propio usuario; la propiedad y los cambios de
                        // rol/estado se validan además en la capa de servicio.
                        .requestMatchers("/api/auth/usuarios", "/api/auth/clientes-sin-usuario")
                                .hasAuthority(ROLE_ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/api/auth/usuarios/*").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/auth/usuarios/*").authenticated()
                        .requestMatchers("/api/auth/usuarios/**").hasAuthority(ROLE_ADMIN)

                        // Pagos online: el cliente inicia su propio checkout; el backoffice también puede asistir.
                        .requestMatchers("/api/pagos/**").hasAnyAuthority(ROLE_CLIENTE, ROLE_ADMIN, ROLE_EMPLEADO)

                        // Productos - GET público, modificaciones solo ADMIN y EMPLEADO.
                        // El reporte interno de stock bajo solo es para backoffice.
                        .requestMatchers(HttpMethod.GET,
                                "/api/celulares/stock-bajo", "/api/accesorios/stock-bajo")
                                .hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.GET, CELULARES_PATH).permitAll()
                        .requestMatchers(HttpMethod.GET, ACCESORIOS_PATH).permitAll()

                        .requestMatchers(HttpMethod.POST, CELULARES_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.PUT, CELULARES_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.PATCH, CELULARES_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.DELETE, CELULARES_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)

                        .requestMatchers(HttpMethod.POST, ACCESORIOS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.PUT, ACCESORIOS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.PATCH, ACCESORIOS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.DELETE, ACCESORIOS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)

                        // Clientes - mi-perfil para CLIENTE; gestión de clientes reservada a ADMIN
                        .requestMatchers("/api/clientes/mi-perfil").hasAnyAuthority(ROLE_CLIENTE, ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers("/api/clientes/**").hasAuthority(ROLE_ADMIN)

                        // Ventas - la tienda exige ROLE_CLIENTE; el backoffice permite ADMIN/EMPLEADO
                        // registrar ventas para un cliente existente. No existe checkout de invitados.
                        .requestMatchers("/api/ventas/mis-ventas").hasAnyAuthority(ROLE_CLIENTE, ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers("/api/ventas/reportes/**").hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.POST, "/api/ventas", "/api/ventas/").hasAnyAuthority(ROLE_CLIENTE, ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.GET, VENTAS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.PUT, VENTAS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.DELETE, VENTAS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)
                        .requestMatchers(HttpMethod.PATCH, VENTAS_PATH).hasAnyAuthority(ROLE_ADMIN, ROLE_EMPLEADO)

                        // Cualquier otro endpoint requiere autenticación
                        .anyRequest().authenticated()
                )
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    private static void writeJsonError(HttpServletResponse response, int status, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\": \"" + message + "\", \"status\": " + status + "}");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
