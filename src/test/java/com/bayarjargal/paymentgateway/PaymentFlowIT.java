package com.bayarjargal.paymentgateway;

import com.bayarjargal.paymentgateway.api.dto.PaymentResponse;
import com.bayarjargal.paymentgateway.api.dto.WebhookConfigResponse;
import com.bayarjargal.paymentgateway.domain.PaymentStatus;
import com.bayarjargal.paymentgateway.infrastructure.persistence.WebhookDeliveryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end test of the payment lifecycle against real PostgreSQL and Redis
 * via Testcontainers. Requires a running Docker daemon (CI provides one; see
 * the README for running locally).
 */
@Tag("integration")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PaymentFlowIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private WebhookDeliveryRepository webhookDeliveryRepository;

    @Test
    @DisplayName("full lifecycle: create -> authorize -> capture -> refund, with idempotent create")
    void fullPaymentLifecycle() {
        String merchantId = "merchant-" + UUID.randomUUID().toString().substring(0, 8);
        String idempotencyKey = UUID.randomUUID().toString();

        // Configure the merchant's webhook endpoint (delivery itself is best-effort here).
        ResponseEntity<WebhookConfigResponse> configResponse = restTemplate.exchange(
                "/api/v1/merchants/{merchantId}/webhook-config",
                HttpMethod.PUT,
                jsonEntity(Map.of("endpointUrl", "http://localhost:59999/hooks", "secret", "whsec_test")),
                WebhookConfigResponse.class,
                merchantId);
        assertThat(configResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(configResponse.getBody()).isNotNull();
        assertThat(configResponse.getBody().secretConfigured()).isTrue();

        // Create a payment.
        Map<String, Object> createBody = Map.of(
                "merchantId", merchantId, "amountMinor", 2500, "currency", "USD", "description", "order-42");
        ResponseEntity<PaymentResponse> created = restTemplate.exchange(
                "/api/v1/payments", HttpMethod.POST,
                jsonEntity(createBody, idempotencyKey), PaymentResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getHeaders().getLocation()).isNotNull();
        PaymentResponse payment = created.getBody();
        assertThat(payment).isNotNull();
        assertThat(payment.status()).isEqualTo(PaymentStatus.CREATED);

        // A retry with the same key returns the same payment, not a new one.
        ResponseEntity<PaymentResponse> replay = restTemplate.exchange(
                "/api/v1/payments", HttpMethod.POST,
                jsonEntity(createBody, idempotencyKey), PaymentResponse.class);
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(replay.getBody()).isNotNull();
        assertThat(replay.getBody().id()).isEqualTo(payment.id());

        // Reusing the key with a different payload is rejected with 422.
        Map<String, Object> conflicting = Map.of(
                "merchantId", merchantId, "amountMinor", 9999, "currency", "USD");
        ResponseEntity<String> conflict = restTemplate.exchange(
                "/api/v1/payments", HttpMethod.POST,
                jsonEntity(conflicting, idempotencyKey), String.class);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

        // Walk the happy path through the state machine.
        assertThat(transition(payment.id(), "authorize").status()).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(transition(payment.id(), "capture").status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(transition(payment.id(), "refund").status()).isEqualTo(PaymentStatus.REFUNDED);

        // A second refund is an illegal transition -> 409 problem+json.
        ResponseEntity<String> illegal = restTemplate.postForEntity(
                "/api/v1/payments/{id}/refund", null, String.class, payment.id());
        assertThat(illegal.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(illegal.getHeaders().getContentType()).isNotNull();
        assertThat(illegal.getHeaders().getContentType()
                .isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue();

        // Every state change enqueued a webhook delivery in the outbox.
        assertThat(webhookDeliveryRepository.findAll())
                .filteredOn(delivery -> delivery.getPaymentId().equals(payment.id()))
                .extracting("eventType")
                .containsExactlyInAnyOrder("payment.authorized", "payment.captured", "payment.refunded");
    }

    @Test
    @DisplayName("stubbed issuer declines amounts ending in 99, payment goes to FAILED")
    void declinedAuthorizationFailsPayment() {
        Map<String, Object> createBody = Map.of(
                "merchantId", "merchant-decline", "amountMinor", 1099, "currency", "EUR");
        ResponseEntity<PaymentResponse> created = restTemplate.exchange(
                "/api/v1/payments", HttpMethod.POST,
                jsonEntity(createBody, UUID.randomUUID().toString()), PaymentResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();

        PaymentResponse failed = transition(created.getBody().id(), "authorize");
        assertThat(failed.status()).isEqualTo(PaymentStatus.FAILED);

        // A FAILED payment cannot be captured.
        ResponseEntity<String> illegal = restTemplate.postForEntity(
                "/api/v1/payments/{id}/capture", null, String.class, failed.id());
        assertThat(illegal.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    private PaymentResponse transition(UUID paymentId, String action) {
        ResponseEntity<PaymentResponse> response = restTemplate.postForEntity(
                "/api/v1/payments/{id}/" + action, null, PaymentResponse.class, paymentId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    private HttpEntity<Map<String, Object>> jsonEntity(Map<String, Object> body) {
        return jsonEntity(body, null);
    }

    private HttpEntity<Map<String, Object>> jsonEntity(Map<String, Object> body, String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        return new HttpEntity<>(body, headers);
    }
}
