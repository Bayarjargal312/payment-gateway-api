package com.bayarjargal.paymentgateway.infrastructure.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Tuning for the webhook delivery pipeline.
 *
 * @param pollInterval   how often the scheduler scans for due deliveries
 * @param batchSize      max deliveries claimed per scheduler tick
 * @param maxAttempts    attempts before a delivery is dead-lettered
 * @param initialDelay   backoff delay after the first failure
 * @param maxDelay       upper bound for the exponential backoff
 * @param connectTimeout HTTP connect timeout for merchant endpoints
 * @param readTimeout    HTTP read timeout for merchant endpoints
 */
@ConfigurationProperties(prefix = "gateway.webhook")
public record WebhookProperties(
        Duration pollInterval,
        int batchSize,
        int maxAttempts,
        Duration initialDelay,
        Duration maxDelay,
        Duration connectTimeout,
        Duration readTimeout) {

    public WebhookProperties {
        if (pollInterval == null) {
            pollInterval = Duration.ofSeconds(5);
        }
        if (batchSize <= 0) {
            batchSize = 20;
        }
        if (maxAttempts <= 0) {
            maxAttempts = 8;
        }
        if (initialDelay == null) {
            initialDelay = Duration.ofSeconds(10);
        }
        if (maxDelay == null) {
            maxDelay = Duration.ofHours(1);
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(3);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(5);
        }
    }
}
