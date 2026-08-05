package com.bayarjargal.paymentgateway.api.dto;

import com.bayarjargal.paymentgateway.domain.Payment;
import com.bayarjargal.paymentgateway.domain.PaymentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public representation of a payment intent.
 */
public record PaymentResponse(
        UUID id,
        String merchantId,
        long amountMinor,
        String currency,
        PaymentStatus status,
        String description,
        Instant createdAt,
        Instant updatedAt) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getMerchantId(),
                payment.getAmountMinor(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getDescription(),
                payment.getCreatedAt(),
                payment.getUpdatedAt());
    }
}
