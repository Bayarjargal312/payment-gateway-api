package com.bayarjargal.paymentgateway.api;

import com.bayarjargal.paymentgateway.api.dto.CreatePaymentRequest;
import com.bayarjargal.paymentgateway.api.dto.PageResponse;
import com.bayarjargal.paymentgateway.api.dto.PaymentResponse;
import com.bayarjargal.paymentgateway.domain.Payment;
import com.bayarjargal.paymentgateway.domain.PaymentService;
import com.bayarjargal.paymentgateway.domain.exception.IdempotencyKeyConflictException;
import com.bayarjargal.paymentgateway.infrastructure.idempotency.IdempotencyRecord;
import com.bayarjargal.paymentgateway.infrastructure.idempotency.IdempotencyService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.UUID;

/**
 * Payment intent endpoints.
 *
 * <p>Creation is idempotent: the mandatory {@code Idempotency-Key} header lets
 * clients retry safely after network failures without double-charging.
 */
@RestController
@Validated
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Payment intent lifecycle")
public class PaymentController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentService paymentService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    public PaymentController(PaymentService paymentService,
                             IdempotencyService idempotencyService,
                             ObjectMapper objectMapper) {
        this.paymentService = paymentService;
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    @Operation(summary = "Create a payment intent",
            description = "Idempotent: retries with the same Idempotency-Key return the original response.")
    public ResponseEntity<PaymentResponse> create(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER)
            @NotBlank(message = "Idempotency-Key header must not be blank")
            @Size(max = 128, message = "Idempotency-Key header must be at most 128 characters")
            String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request,
            UriComponentsBuilder uriBuilder) {

        String requestHash = idempotencyService.hashOf(request);
        var existing = idempotencyService.find(idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            if (!record.requestHash().equals(requestHash)) {
                throw new IdempotencyKeyConflictException(idempotencyKey);
            }
            return ResponseEntity.status(record.httpStatus())
                    .body(readBody(record.responseBody()));
        }

        Payment payment = paymentService.create(
                request.merchantId(), request.amountMinor(), request.currency(), request.description());
        PaymentResponse body = PaymentResponse.from(payment);
        idempotencyService.record(idempotencyKey,
                new IdempotencyRecord(requestHash, HttpStatus.CREATED.value(), writeBody(body)));
        return ResponseEntity
                .created(uriBuilder.path("/api/v1/payments/{id}").buildAndExpand(payment.getId()).toUri())
                .body(body);
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get a payment by id")
    public PaymentResponse get(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.get(paymentId));
    }

    @GetMapping
    @Operation(summary = "List payments (newest first)")
    public PageResponse<PaymentResponse> list(
            @RequestParam(required = false) String merchantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int boundedPage = Math.max(page, 0);
        var pageable = PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(paymentService.list(merchantId, pageable), PaymentResponse::from);
    }

    @PostMapping("/{paymentId}/authorize")
    @Operation(summary = "Authorize a payment",
            description = "Moves CREATED -> AUTHORIZED, or CREATED -> FAILED when the (stubbed) issuer declines.")
    public PaymentResponse authorize(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.authorize(paymentId));
    }

    @PostMapping("/{paymentId}/capture")
    @Operation(summary = "Capture an authorized payment")
    public PaymentResponse capture(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.capture(paymentId));
    }

    @PostMapping("/{paymentId}/refund")
    @Operation(summary = "Refund a captured payment (full refund)")
    public PaymentResponse refund(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.refund(paymentId));
    }

    private String writeBody(PaymentResponse body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize payment response", e);
        }
    }

    private PaymentResponse readBody(String json) {
        try {
            return objectMapper.readValue(json, PaymentResponse.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt recorded idempotent response", e);
        }
    }
}
