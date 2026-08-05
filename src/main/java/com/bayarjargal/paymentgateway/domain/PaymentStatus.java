package com.bayarjargal.paymentgateway.domain;

/**
 * Lifecycle states of a payment intent.
 *
 * <pre>
 * CREATED --> AUTHORIZED --> CAPTURED --> REFUNDED
 *    \             \
 *     +--> FAILED   +--> FAILED
 * </pre>
 */
public enum PaymentStatus {
    CREATED,
    AUTHORIZED,
    CAPTURED,
    FAILED,
    REFUNDED
}
