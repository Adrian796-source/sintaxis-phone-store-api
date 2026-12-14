package com.adrian.sintaxis.security;

import com.adrian.sintaxis.exception.RateLimitExceededException;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rate limiting local con Bucket4j para los flujos de autenticación:
 * - login: límite por IP (por defecto 10 peticiones por minuto)
 * - forgot-password: límite por email (por defecto 3 peticiones por hora),
 *   adicional al cooldown de 60 segundos ya existente en AuthService.
 */
@Service
public class AuthRateLimitService {

    private static final int CLEANUP_INTERVAL = 256;

    private final AuthRateLimitProperties properties;
    private final Map<String, BucketEntry> loginBuckets = new ConcurrentHashMap<>();
    private final Map<String, BucketEntry> forgotPasswordBuckets = new ConcurrentHashMap<>();
    private final AtomicInteger operations = new AtomicInteger();

    public AuthRateLimitService(AuthRateLimitProperties properties) {
        this.properties = properties;
    }

    public void checkLogin(String clientIp) {
        String key = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp;
        AuthRateLimitProperties.Limit limit = validLimit(properties.getLogin(), 10, Duration.ofMinutes(1));
        consume(loginBuckets, key, limit, "Demasiados intentos de inicio de sesión. Intente nuevamente más tarde.");
    }

    public void checkForgotPassword(String email) {
        String key = (email == null || email.isBlank())
                ? "unknown"
                : email.trim().toLowerCase(Locale.ROOT);
        AuthRateLimitProperties.Limit limit = validLimit(
                properties.getForgotPassword(), 3, Duration.ofHours(1));
        consume(forgotPasswordBuckets, key, limit,
                "Demasiadas solicitudes de recuperación de contraseña. Intente nuevamente más tarde.");
    }

    private AuthRateLimitProperties.Limit validLimit(
            AuthRateLimitProperties.Limit configured, long defaultCapacity, Duration defaultWindow) {
        if (configured == null) {
            return new AuthRateLimitProperties.Limit(defaultCapacity, defaultWindow);
        }
        long capacity = configured.getCapacity() > 0 ? configured.getCapacity() : defaultCapacity;
        Duration window = configured.getWindow();
        if (window == null || window.isZero() || window.isNegative()) {
            window = defaultWindow;
        }
        return new AuthRateLimitProperties.Limit(capacity, window);
    }

    private void consume(Map<String, BucketEntry> buckets, String key,
                         AuthRateLimitProperties.Limit limit, String message) {
        BucketEntry entry = buckets.computeIfAbsent(key, k -> new BucketEntry(buildBucket(limit)));
        entry.touch();

        ConsumptionProbe probe = entry.bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            long retryAfterSeconds = Math.max(1L,
                    (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);
            throw new RateLimitExceededException(retryAfterSeconds, message);
        }

        cleanupIfNeeded(buckets, limit.getWindow());
    }

    private Bucket buildBucket(AuthRateLimitProperties.Limit limit) {
        return Bucket.builder()
                .addLimit(bandwidth -> bandwidth
                        .capacity(limit.getCapacity())
                        .refillIntervally(limit.getCapacity(), limit.getWindow()))
                .build();
    }

    private void cleanupIfNeeded(Map<String, BucketEntry> buckets, Duration window) {
        if (operations.incrementAndGet() % CLEANUP_INTERVAL != 0) {
            return;
        }
        long retentionMs = Math.max(window.toMillis() * 2, 60_000L);
        long threshold = System.currentTimeMillis() - retentionMs;
        buckets.entrySet().removeIf(entry -> entry.getValue().lastAccessMillis < threshold);
    }

    private static final class BucketEntry {
        private final Bucket bucket;
        private volatile long lastAccessMillis = System.currentTimeMillis();

        private BucketEntry(Bucket bucket) {
            this.bucket = bucket;
        }

        private void touch() {
            this.lastAccessMillis = System.currentTimeMillis();
        }
    }
}
