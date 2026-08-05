package com.bayarjargal.paymentgateway.domain.exception;

import com.bayarjargal.paymentgateway.domain.PaymentStatus;

/**
 * Thrown when a payment is asked to move along an edge that does not exist in
 * the state machine. Mapped to HTTP 409 Conflict.
 */
public class InvalidStateTransitionException extends RuntimeException {

    private final PaymentStatus from;
    private final PaymentStatus to;

    public InvalidStateTransitionException(PaymentStatus from, PaymentStatus to) {
        super("Illegal payment state transition: %s -> %s".formatted(from, to));
        this.from = from;
        this.to = to;
    }

    public PaymentStatus getFrom() {
        return from;
    }

    public PaymentStatus getTo() {
        return to;
    }
}
