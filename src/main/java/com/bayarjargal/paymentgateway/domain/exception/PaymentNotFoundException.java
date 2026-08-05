package com.bayarjargal.paymentgateway.domain.exception;

import java.util.UUID;

/**
 * Thrown when a payment id does not exist. Mapped to HTTP 404.
 */
public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(UUID paymentId) {
        super("Payment not found: " + paymentId);
    }
}
