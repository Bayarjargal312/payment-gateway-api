package com.bayarjargal.paymentgateway.api;

import com.bayarjargal.paymentgateway.domain.PaymentStateMachine;
import com.bayarjargal.paymentgateway.domain.exception.IdempotencyKeyConflictException;
import com.bayarjargal.paymentgateway.domain.exception.InvalidStateTransitionException;
import com.bayarjargal.paymentgateway.domain.exception.PaymentNotFoundException;
import com.bayarjargal.paymentgateway.domain.exception.WebhookConfigNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Maps domain and framework exceptions to RFC-7807 {@code application/problem+json}
 * responses with stable {@code type} URIs clients can switch on.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String PROBLEM_BASE = "https://github.com/Bayarjargal312/payment-gateway-api/blob/main/README.md#errors";

    @ExceptionHandler(PaymentNotFoundException.class)
    public ProblemDetail handlePaymentNotFound(PaymentNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Payment Not Found", ex.getMessage(), "payment-not-found");
    }

    @ExceptionHandler(WebhookConfigNotFoundException.class)
    public ProblemDetail handleWebhookConfigNotFound(WebhookConfigNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Webhook Config Not Found", ex.getMessage(), "webhook-config-not-found");
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public ProblemDetail handleInvalidTransition(InvalidStateTransitionException ex) {
        ProblemDetail detail = problem(HttpStatus.CONFLICT, "Invalid Payment State Transition",
                ex.getMessage(), "invalid-state-transition");
        detail.setProperty("currentStatus", ex.getFrom().name());
        detail.setProperty("requestedStatus", ex.getTo().name());
        detail.setProperty("allowedTransitions",
                PaymentStateMachine.allowedTargets(ex.getFrom()).stream()
                        .map(Enum::name)
                        .sorted()
                        .toList());
        return detail;
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ProblemDetail handleIdempotencyConflict(IdempotencyKeyConflictException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency Key Conflict",
                ex.getMessage(), "idempotency-key-conflict");
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "Concurrent Modification",
                "The payment was modified by another request; retry with fresh state.",
                "concurrent-modification");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getField(),
                        error.getDefaultMessage() != null ? error.getDefaultMessage() : "invalid"));
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Validation Failed",
                "One or more request fields are invalid.", "validation-failed");
        detail.setProperty("fieldErrors", fieldErrors);
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .map(violation -> violation.getMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, "Validation Failed", message, "validation-failed");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Missing Request Header",
                "Required header '%s' is missing.".formatted(ex.getHeaderName()), "missing-header");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Malformed Request Body",
                "The request body could not be parsed as JSON.", "malformed-body");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid Parameter",
                "Parameter '%s' has an invalid value.".formatted(ex.getName()), "invalid-parameter");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error",
                "An unexpected error occurred.", "internal-error");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detailMessage, String slug) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, detailMessage);
        detail.setTitle(title);
        detail.setType(URI.create(PROBLEM_BASE + "-" + slug));
        return detail;
    }
}
