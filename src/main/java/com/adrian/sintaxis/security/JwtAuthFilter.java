package com.adrian.sintaxis.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final TokenBlacklistService tokenBlacklistService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        String path = request.getRequestURI();
        return path.equals("/api/auth/login") ||
                path.equals("/api/auth/register") ||
                path.startsWith("/api/imagenes/") ||
                path.startsWith("/swagger-ui") ||
                path.startsWith("/v3/api-docs") ||
                path.startsWith("/swagger-resources") ||
                path.startsWith("/webjars") ||
                path.equals("/v3/api-docs.yaml") ||
                path.equals("/swagger-ui.html");
    }


    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        if (path.equals("/api/auth/login") || path.equals("/api/auth/register")) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");


        // VALIDAR QUE EL HEADER EXISTA
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        //  VERIFICAR SI EL TOKEN ESTÁ EN LA BLACKLIST
        if (tokenBlacklistService.isBlacklisted(token)) {
            writeUnauthorized(response, "Token invalidado. Por favor, inicie sesión nuevamente.");
            return;
        }

        try {
            String email = jwtService.extraerEmail(token);

            if (email != null) {
                UserDetails userDetails = userDetailsService.loadUserByUsername(email);
                if (jwtService.esTokenValido(token, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken =
                            new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    // El token es la única fuente de verdad: sobrescribe cualquier
                    // Authentication residual del hilo del servidor.
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                } else {
                    // Token válido criptográficamente pero revocado, vencido o de
                    // un usuario desactivado: no debe continuar como anónimo.
                    SecurityContextHolder.clearContext();
                    writeUnauthorized(response, "Token inválido o expirado. Por favor, inicie sesión nuevamente.");
                    return;
                }
            }
        } catch (JwtException | IllegalArgumentException ex) {
            // Token expirado, malformado o con firma inválida: responder 401
            // en lugar de dejar que la excepción derive en un 500.
            SecurityContextHolder.clearContext();
            writeUnauthorized(response, "Token inválido o expirado. Por favor, inicie sesión nuevamente.");
            return;
        } catch (UsernameNotFoundException ex) {
            // El usuario del token ya no existe o fue desactivado.
            SecurityContextHolder.clearContext();
            writeUnauthorized(response, "Usuario no válido. Por favor, inicie sesión nuevamente.");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response, String mensaje) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\": \"" + mensaje + "\", \"status\": 401}");
    }
}
