package com.bayarjargal.paymentgateway.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Per-merchant webhook destination. The optional secret is used to compute an
 * HMAC-SHA256 signature over the payload so merchants can verify authenticity.
 */
@Entity
@Table(name = "merchant_webhook_configs")
public class MerchantWebhookConfig {

    @Id
    @Column(name = "merchant_id", nullable = false, updatable = false, length = 64)
    private String merchantId;

    @Column(name = "endpoint_url", nullable = false, length = 512)
    private String endpointUrl;

    @Column(name = "secret", length = 128)
    private String secret;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MerchantWebhookConfig() {
        // for JPA
    }

    public MerchantWebhookConfig(String merchantId, String endpointUrl, String secret, boolean enabled) {
        this.merchantId = merchantId;
        this.endpointUrl = endpointUrl;
        this.secret = secret;
        this.enabled = enabled;
    }

    public void update(String endpointUrl, String secret, boolean enabled) {
        this.endpointUrl = endpointUrl;
        this.secret = secret;
        this.enabled = enabled;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public String getMerchantId() {
        return merchantId;
    }

    public String getEndpointUrl() {
        return endpointUrl;
    }

    public String getSecret() {
        return secret;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
