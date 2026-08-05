package com.bayarjargal.paymentgateway.infrastructure.webhook;

import java.time.Duration;

/**
 * Pure exponential backoff: delay(n) = initialDelay * 2^(n-1), capped at
 * maxDelay. Deterministic on purpose so retry schedules are predictable and
 * trivially testable.
 */
public final class BackoffCalculator {

    private final Duration initialDelay;
    private final Duration maxDelay;

    public BackoffCalculator(Duration initialDelay, Duration maxDelay) {
        if (initialDelay.isNegative() || initialDelay.isZero()) {
            throw new IllegalArgumentException("initialDelay must be positive");
        }
        if (maxDelay.compareTo(initialDelay) < 0) {
            throw new IllegalArgumentException("maxDelay must be >= initialDelay");
        }
        this.initialDelay = initialDelay;
        this.maxDelay = maxDelay;
    }

    /**
     * Delay to wait before retry number {@code attempt} (1-based: the delay
     * applied after the {@code attempt}-th failure).
     */
    public Duration delayForAttempt(int attempt) {
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be >= 1, got " + attempt);
        }
        // Guard the shift: beyond 62 doublings a long would overflow long millis anyway.
        int exponent = Math.min(attempt - 1, 62);
        long multiplier = 1L << exponent;
        long baseMillis = initialDelay.toMillis();
        long delayMillis;
        try {
            delayMillis = Math.multiplyExact(baseMillis, multiplier);
        } catch (ArithmeticException overflow) {
            return maxDelay;
        }
        Duration delay = Duration.ofMillis(delayMillis);
        return delay.compareTo(maxDelay) > 0 ? maxDelay : delay;
    }
}
