package com.bayarjargal.paymentgateway.api.dto;

import com.bayarjargal.paymentgateway.domain.MerchantWebhookConfig;

import java.time.Instant;

/**
 * Public representation of a merchant webhook configuration. The secret is
 * never echoed back; only its presence is exposed.
 */
public record WebhookConfigResponse(
        String merchantId,
        String endpointUrl,
        boolean secretConfigured,
        boolean enabled,
        Instant updatedAt) {

    public static WebhookConfigResponse from(MerchantWebhookConfig config) {
        return new WebhookConfigResponse(
                config.getMerchantId(),
                config.getEndpointUrl(),
                config.getSecret() != null && !config.getSecret().isBlank(),
                config.isEnabled(),
                config.getUpdatedAt());
    }
}
