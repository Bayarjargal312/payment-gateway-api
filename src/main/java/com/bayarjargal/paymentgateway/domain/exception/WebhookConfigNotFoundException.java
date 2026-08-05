package com.bayarjargal.paymentgateway.domain.exception;

/**
 * Thrown when a merchant has no webhook configuration. Mapped to HTTP 404.
 */
public class WebhookConfigNotFoundException extends RuntimeException {

    public WebhookConfigNotFoundException(String merchantId) {
        super("No webhook configuration for merchant: " + merchantId);
    }
}
