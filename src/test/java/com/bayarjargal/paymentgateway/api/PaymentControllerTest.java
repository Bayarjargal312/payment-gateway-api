package com.bayarjargal.paymentgateway.api;

import com.bayarjargal.paymentgateway.api.dto.PaymentResponse;
import com.bayarjargal.paymentgateway.domain.Payment;
import com.bayarjargal.paymentgateway.domain.PaymentService;
import com.bayarjargal.paymentgateway.domain.PaymentStatus;
import com.bayarjargal.paymentgateway.domain.exception.InvalidStateTransitionException;
import com.bayarjargal.paymentgateway.domain.exception.PaymentNotFoundException;
import com.bayarjargal.paymentgateway.infrastructure.idempotency.IdempotencyRecord;
import com.bayarjargal.paymentgateway.infrastructure.idempotency.IdempotencyService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    private static final String IDEMPOTENCY_KEY = "test-key-123";
    private static final String REQUEST_HASH = "hash-abc";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PaymentService paymentService;

    @MockBean
    private IdempotencyService idempotencyService;

    private Payment newPayment() {
        return new Payment(UUID.randomUUID(), "merchant-1", 1050L, "USD", "coffee");
    }

    private String createBody() {
        return """
                {"merchantId":"merchant-1","amountMinor":1050,"currency":"USD","description":"coffee"}
                """;
    }

    @Test
    @DisplayName("POST /payments creates a payment and records the idempotent response")
    void createReturns201() throws Exception {
        Payment payment = newPayment();
        when(idempotencyService.hashOf(any())).thenReturn(REQUEST_HASH);
        when(idempotencyService.find(IDEMPOTENCY_KEY)).thenReturn(Optional.empty());
        when(paymentService.create(eq("merchant-1"), eq(1050L), eq("USD"), eq("coffee")))
                .thenReturn(payment);

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", IDEMPOTENCY_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.endsWith("/api/v1/payments/" + payment.getId())))
                .andExpect(jsonPath("$.id").value(payment.getId().toString()))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.amountMinor").value(1050));

        verify(idempotencyService).record(eq(IDEMPOTENCY_KEY), any(IdempotencyRecord.class));
    }

    @Test
    @DisplayName("POST /payments replays the recorded response for a duplicate key")
    void createReplaysRecordedResponse() throws Exception {
        Payment payment = newPayment();
        String recordedBody = objectMapper.writeValueAsString(PaymentResponse.from(payment));
        when(idempotencyService.hashOf(any())).thenReturn(REQUEST_HASH);
        when(idempotencyService.find(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(new IdempotencyRecord(REQUEST_HASH, 201, recordedBody)));

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", IDEMPOTENCY_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(payment.getId().toString()));

        verify(paymentService, never()).create(anyString(), anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("POST /payments returns 422 when the key is reused with a different payload")
    void createRejectsKeyReuseWithDifferentPayload() throws Exception {
        when(idempotencyService.hashOf(any())).thenReturn("different-hash");
        when(idempotencyService.find(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(new IdempotencyRecord(REQUEST_HASH, 201, "{}")));

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", IDEMPOTENCY_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content_isProblemJson())
                .andExpect(jsonPath("$.title").value("Idempotency Key Conflict"));

        verify(paymentService, never()).create(anyString(), anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("POST /payments without an Idempotency-Key returns 400")
    void createRequiresIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody()))
                .andExpect(status().isBadRequest())
                .andExpect(content_isProblemJson())
                .andExpect(jsonPath("$.title").value("Missing Request Header"));
    }

    @Test
    @DisplayName("POST /payments with invalid fields returns 400 with field errors")
    void createValidatesBody() throws Exception {
        String invalid = """
                {"merchantId":"","amountMinor":-5,"currency":"US_DOLLARS"}
                """;

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", IDEMPOTENCY_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(content_isProblemJson())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.fieldErrors.amountMinor").exists())
                .andExpect(jsonPath("$.fieldErrors.currency").exists());
    }

    @Test
    @DisplayName("GET /payments/{id} returns 404 problem+json for an unknown payment")
    void getUnknownPaymentReturns404() throws Exception {
        UUID unknownId = UUID.randomUUID();
        when(paymentService.get(unknownId)).thenThrow(new PaymentNotFoundException(unknownId));

        mockMvc.perform(get("/api/v1/payments/{id}", unknownId))
                .andExpect(status().isNotFound())
                .andExpect(content_isProblemJson())
                .andExpect(jsonPath("$.title").value("Payment Not Found"));
    }

    @Test
    @DisplayName("GET /payments returns a stable pagination envelope")
    void listReturnsPageEnvelope() throws Exception {
        when(paymentService.list(eq(null), any()))
                .thenReturn(new PageImpl<>(List.of(newPayment())));

        mockMvc.perform(get("/api/v1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].merchantId").value("merchant-1"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("POST /payments/{id}/capture on a CREATED payment returns 409 with allowed transitions")
    void invalidTransitionReturns409() throws Exception {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.capture(paymentId)).thenThrow(
                new InvalidStateTransitionException(PaymentStatus.CREATED, PaymentStatus.CAPTURED));

        mockMvc.perform(post("/api/v1/payments/{id}/capture", paymentId))
                .andExpect(status().isConflict())
                .andExpect(content_isProblemJson())
                .andExpect(jsonPath("$.title").value("Invalid Payment State Transition"))
                .andExpect(jsonPath("$.currentStatus").value("CREATED"))
                .andExpect(jsonPath("$.requestedStatus").value("CAPTURED"))
                .andExpect(jsonPath("$.allowedTransitions").isArray());
    }

    @Test
    @DisplayName("POST /payments/{id}/authorize returns the updated payment")
    void authorizeReturnsUpdatedPayment() throws Exception {
        Payment payment = newPayment();
        payment.transitionTo(PaymentStatus.AUTHORIZED);
        when(paymentService.authorize(payment.getId())).thenReturn(payment);

        mockMvc.perform(post("/api/v1/payments/{id}/authorize", payment.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHORIZED"));
    }

    private static org.springframework.test.web.servlet.ResultMatcher content_isProblemJson() {
        return result -> {
            String contentType = result.getResponse().getContentType();
            if (contentType == null || !contentType.contains("application/problem+json")) {
                throw new AssertionError("Expected application/problem+json but got: " + contentType);
            }
        };
    }
}
