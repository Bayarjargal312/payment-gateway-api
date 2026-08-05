package com.bayarjargal.paymentgateway.infrastructure.webhook;

import com.bayarjargal.paymentgateway.domain.MerchantWebhookConfig;
import com.bayarjargal.paymentgateway.domain.WebhookDelivery;
import com.bayarjargal.paymentgateway.domain.WebhookDeliveryStatus;
import com.bayarjargal.paymentgateway.infrastructure.persistence.MerchantWebhookConfigRepository;
import com.bayarjargal.paymentgateway.infrastructure.persistence.WebhookDeliveryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Drains the webhook outbox. Each tick claims a batch of due PENDING
 * deliveries, attempts each one, and reschedules failures with exponential
 * backoff until {@code maxAttempts}, after which the row is dead-lettered.
 */
@Component
public class WebhookDeliveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryScheduler.class);

    private final WebhookDeliveryRepository deliveryRepository;
    private final MerchantWebhookConfigRepository configRepository;
    private final WebhookClient webhookClient;
    private final WebhookProperties properties;
    private final BackoffCalculator backoffCalculator;

    public WebhookDeliveryScheduler(WebhookDeliveryRepository deliveryRepository,
                                    MerchantWebhookConfigRepository configRepository,
                                    WebhookClient webhookClient,
                                    WebhookProperties properties) {
        this.deliveryRepository = deliveryRepository;
        this.configRepository = configRepository;
        this.webhookClient = webhookClient;
        this.properties = properties;
        this.backoffCalculator = new BackoffCalculator(properties.initialDelay(), properties.maxDelay());
    }

    @Scheduled(fixedDelayString = "${gateway.webhook.poll-interval:PT5S}")
    @Transactional
    public void deliverDueWebhooks() {
        List<WebhookDelivery> due = deliveryRepository
                .findByStatusAndNextAttemptAtBeforeOrderByNextAttemptAtAsc(
                        WebhookDeliveryStatus.PENDING,
                        Instant.now(),
                        PageRequest.of(0, properties.batchSize()));
        for (WebhookDelivery delivery : due) {
            attempt(delivery);
        }
    }

    private void attempt(WebhookDelivery delivery) {
        Optional<MerchantWebhookConfig> config = configRepository.findById(delivery.getMerchantId());
        if (config.isEmpty() || !config.get().isEnabled()) {
            reschedule(delivery, "No enabled webhook configuration for merchant");
            return;
        }
        try {
            webhookClient.deliver(
                    config.get().getEndpointUrl(),
                    delivery.getEventType(),
                    delivery.getPayload(),
                    config.get().getSecret());
            delivery.markDelivered();
            log.info("Delivered webhook {} ({}) after {} retries",
                    delivery.getId(), delivery.getEventType(), delivery.getAttempts());
        } catch (Exception e) {
            reschedule(delivery, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    private void reschedule(WebhookDelivery delivery, String error) {
        Duration delay = backoffCalculator.delayForAttempt(delivery.getAttempts() + 1);
        delivery.markAttemptFailed(error, Instant.now().plus(delay), properties.maxAttempts());
        if (delivery.getStatus() == WebhookDeliveryStatus.DEAD_LETTER) {
            log.warn("Webhook {} dead-lettered after {} attempts: {}",
                    delivery.getId(), delivery.getAttempts(), error);
        } else {
            log.debug("Webhook {} attempt {} failed, retrying in {}: {}",
                    delivery.getId(), delivery.getAttempts(), delay, error);
        }
    }
}
