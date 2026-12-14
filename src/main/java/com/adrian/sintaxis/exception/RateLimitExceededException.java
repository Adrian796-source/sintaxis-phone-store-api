package com.adrian.sintaxis.exception;

/**
 * Se lanza cuando se supera un límite de peticiones. El handler HTTP responde
 * 429 Too Many Requests e incluye el header Retry-After en segundos.
 */
public class RateLimitExceededException extends RuntimeException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds, String message) {
        super(message);
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
