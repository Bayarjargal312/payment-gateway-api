package com.bayarjargal.paymentgateway.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a payment intent. Amounts are minor units
 * (e.g. 1050 = $10.50 for USD) to keep money arithmetic exact.
 */
public record CreatePaymentRequest(

        @NotBlank(message = "merchantId is required")
        @Size(max = 64, message = "merchantId must be at most 64 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "merchantId may only contain letters, digits, '-' and '_'")
        String merchantId,

        @NotNull(message = "amountMinor is required")
        @Positive(message = "amountMinor must be positive")
        Long amountMinor,

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @Size(max = 255, message = "description must be at most 255 characters")
        String description) {
}
