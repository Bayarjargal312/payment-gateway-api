package com.bayarjargal.paymentgateway.infrastructure.persistence;

import com.bayarjargal.paymentgateway.domain.MerchantWebhookConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantWebhookConfigRepository extends JpaRepository<MerchantWebhookConfig, String> {
}
