package com.bayarjargal.paymentgateway.domain;

import com.bayarjargal.paymentgateway.domain.exception.PaymentNotFoundException;
import com.bayarjargal.paymentgateway.infrastructure.persistence.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application service for the payment lifecycle. Every state change happens in
 * a single transaction together with the outbox row for the webhook, so state
 * and notification can never diverge.
 */
@Service
public class PaymentService {

    /**
     * Simulated issuer rule for demo purposes: amounts whose minor units end
     * in 99 are declined at authorization (documented in the README).
     */
    private static final long DECLINE_SUFFIX = 99;

    private final PaymentRepository paymentRepository;
    private final WebhookNotifier webhookNotifier;

    public PaymentService(PaymentRepository paymentRepository, WebhookNotifier webhookNotifier) {
        this.paymentRepository = paymentRepository;
        this.webhookNotifier = webhookNotifier;
    }

    @Transactional
    public Payment create(String merchantId, long amountMinor, String currency, String description) {
        Payment payment = new Payment(UUID.randomUUID(), merchantId, amountMinor,
                currency.toUpperCase(), description);
        return paymentRepository.save(payment);
    }

    @Transactional(readOnly = true)
    public Payment get(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    @Transactional(readOnly = true)
    public Page<Payment> list(String merchantId, Pageable pageable) {
        if (merchantId == null || merchantId.isBlank()) {
            return paymentRepository.findAll(pageable);
        }
        return paymentRepository.findByMerchantId(merchantId, pageable);
    }

    @Transactional
    public Payment authorize(UUID paymentId) {
        Payment payment = get(paymentId);
        if (payment.getAmountMinor() % 100 == DECLINE_SUFFIX) {
            payment.transitionTo(PaymentStatus.FAILED);
            webhookNotifier.enqueue(payment, "payment.failed");
        } else {
            payment.transitionTo(PaymentStatus.AUTHORIZED);
            webhookNotifier.enqueue(payment, "payment.authorized");
        }
        return payment;
    }

    @Transactional
    public Payment capture(UUID paymentId) {
        Payment payment = get(paymentId);
        payment.transitionTo(PaymentStatus.CAPTURED);
        webhookNotifier.enqueue(payment, "payment.captured");
        return payment;
    }

    @Transactional
    public Payment refund(UUID paymentId) {
        Payment payment = get(paymentId);
        payment.transitionTo(PaymentStatus.REFUNDED);
        webhookNotifier.enqueue(payment, "payment.refunded");
        return payment;
    }
}
