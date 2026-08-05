package com.bayarjargal.paymentgateway.infrastructure.idempotency;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Tuning for idempotency-key storage.
 *
 * @param ttl how long a key and its recorded response are retained in Redis
 */
@ConfigurationProperties(prefix = "gateway.idempotency")
public record IdempotencyProperties(Duration ttl) {

    public IdempotencyProperties {
        if (ttl == null) {
            ttl = Duration.ofHours(24);
        }
    }
}
