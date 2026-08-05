package com.bayarjargal.paymentgateway.domain;

import com.bayarjargal.paymentgateway.domain.exception.WebhookConfigNotFoundException;
import com.bayarjargal.paymentgateway.infrastructure.persistence.MerchantWebhookConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages per-merchant webhook destinations.
 */
@Service
public class MerchantWebhookConfigService {

    private final MerchantWebhookConfigRepository repository;

    public MerchantWebhookConfigService(MerchantWebhookConfigRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public MerchantWebhookConfig upsert(String merchantId, String endpointUrl, String secret, boolean enabled) {
        return repository.findById(merchantId)
                .map(existing -> {
                    existing.update(endpointUrl, secret, enabled);
                    return existing;
                })
                .orElseGet(() -> repository.save(
                        new MerchantWebhookConfig(merchantId, endpointUrl, secret, enabled)));
    }

    @Transactional(readOnly = true)
    public MerchantWebhookConfig get(String merchantId) {
        return repository.findById(merchantId)
                .orElseThrow(() -> new WebhookConfigNotFoundException(merchantId));
    }
}
