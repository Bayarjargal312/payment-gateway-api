package com.bayarjargal.paymentgateway.infrastructure.idempotency;

import com.bayarjargal.paymentgateway.api.dto.CreatePaymentRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    private static final Duration TTL = Duration.ofHours(24);

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private IdempotencyService service;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        service = new IdempotencyService(redisTemplate, objectMapper, new IdempotencyProperties(TTL));
    }

    @Test
    @DisplayName("find returns empty when the key is unknown")
    void findReturnsEmptyForUnknownKey() {
        when(valueOperations.get("idempotency:key-1")).thenReturn(null);

        assertThat(service.find("key-1")).isEmpty();
    }

    @Test
    @DisplayName("find deserializes a previously stored record")
    void findDeserializesStoredRecord() throws Exception {
        IdempotencyRecord stored = new IdempotencyRecord("abc123", 201, "{\"id\":\"x\"}");
        when(valueOperations.get("idempotency:key-1"))
                .thenReturn(objectMapper.writeValueAsString(stored));

        Optional<IdempotencyRecord> found = service.find("key-1");

        assertThat(found).contains(stored);
    }

    @Test
    @DisplayName("record stores with SET NX and the configured TTL")
    void recordUsesSetIfAbsentWithTtl() {
        IdempotencyRecord record = new IdempotencyRecord("abc123", 201, "{}");

        service.record("key-1", record);

        verify(valueOperations).setIfAbsent(eq("idempotency:key-1"), anyString(), eq(TTL));
    }

    @Test
    @DisplayName("hashOf is stable for equal payloads")
    void hashIsStableForEqualPayloads() {
        CreatePaymentRequest a = new CreatePaymentRequest("m-1", 1050L, "USD", "coffee");
        CreatePaymentRequest b = new CreatePaymentRequest("m-1", 1050L, "USD", "coffee");

        assertThat(service.hashOf(a)).isEqualTo(service.hashOf(b));
    }

    @Test
    @DisplayName("hashOf differs when any field differs")
    void hashDiffersForDifferentPayloads() {
        CreatePaymentRequest base = new CreatePaymentRequest("m-1", 1050L, "USD", "coffee");

        assertThat(service.hashOf(base))
                .isNotEqualTo(service.hashOf(new CreatePaymentRequest("m-2", 1050L, "USD", "coffee")))
                .isNotEqualTo(service.hashOf(new CreatePaymentRequest("m-1", 1051L, "USD", "coffee")))
                .isNotEqualTo(service.hashOf(new CreatePaymentRequest("m-1", 1050L, "EUR", "coffee")))
                .isNotEqualTo(service.hashOf(new CreatePaymentRequest("m-1", 1050L, "USD", "tea")));
    }

    @Test
    @DisplayName("hashOf produces a 64-char hex SHA-256 digest")
    void hashLooksLikeSha256Hex() {
        String hash = service.hashOf(new CreatePaymentRequest("m-1", 1L, "USD", null));

        assertThat(hash).hasSize(64).matches("[0-9a-f]+");
    }
}
