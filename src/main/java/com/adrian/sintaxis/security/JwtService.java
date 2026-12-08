package com.adrian.sintaxis.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Date;
import java.util.function.Function;

@Service
public class JwtService {

    /**
     * Huella del hash de contraseña embebida en el token. Permite revocar de
     * forma inmediata todos los JWT de un usuario cuando su contraseña cambia,
     * sin necesidad de enumerar tokens ni agregar estado extra en la base.
     */
    private static final String CLAIM_TOKEN_FINGERPRINT = "tv";
    private static final String CLAIM_ROL = "rol";

    @Value("${jwt.secret}")
    private String secretKey;

    @Value("${jwt.expiration}")
    private long expiration;

    public String generarToken(UserDetails userDetails) {
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .claim(CLAIM_ROL, userDetails.getAuthorities().iterator().next().getAuthority())
                .claim(CLAIM_TOKEN_FINGERPRINT, huellaPassword(userDetails.getPassword()))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSecretKey())
                .compact();
    }

    public String extraerEmail(String token) {
        return extraerClaim(token, Claims::getSubject);
    }

    public boolean esTokenValido(String token, UserDetails userDetails) {
        try {
            if (userDetails == null || !userDetails.isEnabled()) {
                return false;
            }
            if (!extraerEmail(token).equals(userDetails.getUsername())) {
                return false;
            }
            if (esTokenExpirado(token)) {
                return false;
            }
            String recibida = extraerClaim(token,
                    claims -> claims.get(CLAIM_TOKEN_FINGERPRINT, String.class));
            String esperada = huellaPassword(userDetails.getPassword());
            return recibida != null
                    && MessageDigest.isEqual(
                            esperada.getBytes(StandardCharsets.UTF_8),
                            recibida.getBytes(StandardCharsets.UTF_8));
        } catch (JwtException | IllegalArgumentException ex) {
            // Un token expirado, malformado, sin huella o con firma inválida no es válido.
            return false;
        }
    }

    private boolean esTokenExpirado(String token) {
        return extraerClaim(token, Claims::getExpiration).before(new Date());
    }

    private <T> T extraerClaim(String token, Function<Claims, T> resolver) {
        Claims claims = Jwts.parser()
                .verifyWith(getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return resolver.apply(claims);
    }

    private SecretKey getSecretKey() {
        return Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Deriva una huella no reversible a partir del hash BCrypt y el secreto del
     * servidor. Nunca se expone el hash de la contraseña en el token.
     */
    private String huellaPassword(String passwordHash) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String material = secretKey + ":" + (passwordHash == null ? "" : passwordHash);
            byte[] hash = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en la JVM", e);
        }
    }
}
