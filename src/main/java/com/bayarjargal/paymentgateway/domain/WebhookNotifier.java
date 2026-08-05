package com.bayarjargal.paymentgateway.domain;

import com.bayarjargal.paymentgateway.infrastructure.persistence.WebhookDeliveryRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Enqueues webhook deliveries into the outbox table. Must be called inside the
 * transaction that changes payment state so the row commits atomically with it.
 */
@Component
public class WebhookNotifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookNotifier.class);

    private final WebhookDeliveryRepository deliveryRepository;
    private final ObjectMapper objectMapper;

    public WebhookNotifier(WebhookDeliveryRepository deliveryRepository, ObjectMapper objectMapper) {
        this.deliveryRepository = deliveryRepository;
        this.objectMapper = objectMapper;
    }

    public void enqueue(Payment payment, String eventType) {
        UUID eventId = UUID.randomUUID();
        String payload = serialize(Map.of(
                "eventId", eventId.toString(),
                "eventType", eventType,
                "paymentId", payment.getId().toString(),
                "merchantId", payment.getMerchantId(),
                "amountMinor", payment.getAmountMinor(),
                "currency", payment.getCurrency(),
                "status", payment.getStatus().name(),
                "occurredAt", Instant.now().toString()
        ));
        WebhookDelivery delivery = new WebhookDelivery(
                eventId, payment.getId(), payment.getMerchantId(), eventType, payload);
        deliveryRepository.save(delivery);
        log.debug("Enqueued webhook {} for payment {}", eventType, payment.getId());
    }

    private String serialize(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize webhook payload", e);
        }
    }
}
