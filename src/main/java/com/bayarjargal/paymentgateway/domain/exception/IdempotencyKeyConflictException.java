package com.bayarjargal.paymentgateway.domain.exception;

/**
 * Thrown when a client reuses an Idempotency-Key with a different request
 * payload. Mapped to HTTP 422 Unprocessable Entity.
 */
public class IdempotencyKeyConflictException extends RuntimeException {

    public IdempotencyKeyConflictException(String key) {
        super("Idempotency key '%s' was already used with a different request payload".formatted(key));
    }
}
