package com.bayarjargal.paymentgateway.infrastructure.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Stores idempotency keys and their recorded responses in Redis.
 *
 * <p>Redis fits this problem well: keys are short-lived (TTL handles cleanup
 * for free), lookups sit on the hot path of every POST, and the data is
 * derivable — losing it only weakens the duplicate-suppression window, it
 * never corrupts payment state.
 */
@Service
public class IdempotencyService {

    private static final String KEY_PREFIX = "idempotency:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final IdempotencyProperties properties;

    public IdempotencyService(StringRedisTemplate redisTemplate,
                              ObjectMapper objectMapper,
                              IdempotencyProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Looks up a previously recorded response for the given idempotency key.
     */
    public Optional<IdempotencyRecord> find(String key) {
        String json = redisTemplate.opsForValue().get(KEY_PREFIX + key);
        if (json == null) {
            return Optional.empty();
        }
        return Optional.of(deserialize(json));
    }

    /**
     * Records the response produced for this key. Uses SET NX so a concurrent
     * duplicate cannot overwrite the first recorded response.
     */
    public void record(String key, IdempotencyRecord record) {
        redisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + key, serialize(record), properties.ttl());
    }

    /**
     * Computes a stable SHA-256 hex digest of the request body used to detect
     * key reuse with a different payload.
     */
    public String hashOf(Object requestBody) {
        try {
            byte[] canonical = objectMapper.writeValueAsBytes(requestBody);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical));
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Failed to hash request body", e);
        }
    }

    private String serialize(IdempotencyRecord record) {
        try {
            return objectMapper.writeValueAsString(record);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize idempotency record", e);
        }
    }

    private IdempotencyRecord deserialize(String json) {
        try {
            return objectMapper.readValue(json, IdempotencyRecord.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt idempotency record in Redis", e);
        }
    }
}
