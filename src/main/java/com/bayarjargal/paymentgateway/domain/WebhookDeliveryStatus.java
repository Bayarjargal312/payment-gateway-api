package com.bayarjargal.paymentgateway.domain;

/**
 * Delivery lifecycle of a queued webhook.
 */
public enum WebhookDeliveryStatus {
    /** Waiting for (re)delivery. */
    PENDING,
    /** Endpoint acknowledged with a 2xx response. */
    DELIVERED,
    /** Exhausted all retry attempts; requires manual intervention. */
    DEAD_LETTER
}
