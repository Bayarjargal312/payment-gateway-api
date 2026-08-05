package com.bayarjargal.paymentgateway.infrastructure.idempotency;

/**
 * What we remember about a completed request under an idempotency key.
 *
 * @param requestHash  SHA-256 hex digest of the canonical request body
 * @param httpStatus   status code originally returned
 * @param responseBody JSON body originally returned
 */
public record IdempotencyRecord(String requestHash, int httpStatus, String responseBody) {
}
