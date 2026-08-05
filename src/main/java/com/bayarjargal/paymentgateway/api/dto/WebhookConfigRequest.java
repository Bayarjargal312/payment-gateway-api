package com.bayarjargal.paymentgateway.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for configuring a merchant's webhook endpoint.
 */
public record WebhookConfigRequest(

        @NotBlank(message = "endpointUrl is required")
        @Size(max = 512, message = "endpointUrl must be at most 512 characters")
        @Pattern(regexp = "^https?://.+", message = "endpointUrl must be an http(s) URL")
        String endpointUrl,

        @Size(max = 128, message = "secret must be at most 128 characters")
        String secret,

        Boolean enabled) {

    /** Defaults to enabled when the field is omitted. */
    public boolean enabledOrDefault() {
        return enabled == null || enabled;
    }
}
