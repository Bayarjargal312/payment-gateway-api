package com.bayarjargal.paymentgateway.infrastructure.persistence;

import com.bayarjargal.paymentgateway.domain.WebhookDelivery;
import com.bayarjargal.paymentgateway.domain.WebhookDeliveryStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {

    List<WebhookDelivery> findByStatusAndNextAttemptAtBeforeOrderByNextAttemptAtAsc(
            WebhookDeliveryStatus status, Instant cutoff, Pageable pageable);
}
