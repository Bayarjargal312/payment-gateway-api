package com.bayarjargal.paymentgateway.infrastructure.webhook;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Thin HTTP client that posts webhook payloads to merchant endpoints.
 *
 * <p>When the merchant has a secret configured, the payload is signed with
 * HMAC-SHA256 and the hex digest is sent in {@code X-Webhook-Signature} so the
 * receiver can verify origin and integrity.
 */
@Component
public class WebhookClient {

    public static final String SIGNATURE_HEADER = "X-Webhook-Signature";
    public static final String EVENT_TYPE_HEADER = "X-Webhook-Event";

    private final RestClient restClient;

    public WebhookClient(WebhookProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Delivers the payload. Throws on any non-2xx response or transport error;
     * the caller owns retry semantics.
     */
    public void deliver(String endpointUrl, String eventType, String payload, String secret) {
        RestClient.RequestBodySpec request = restClient.post()
                .uri(endpointUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header(EVENT_TYPE_HEADER, eventType);
        if (secret != null && !secret.isBlank()) {
            request = request.header(SIGNATURE_HEADER, sign(payload, secret));
        }
        request.body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    static String sign(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign webhook payload", e);
        }
    }
}
