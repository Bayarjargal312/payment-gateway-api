package com.bayarjargal.paymentgateway.infrastructure.webhook;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class BackoffCalculatorTest {

    private final BackoffCalculator calculator =
            new BackoffCalculator(Duration.ofSeconds(10), Duration.ofHours(1));

    @Test
    @DisplayName("delay doubles on every attempt")
    void delayDoublesPerAttempt() {
        assertThat(calculator.delayForAttempt(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(calculator.delayForAttempt(2)).isEqualTo(Duration.ofSeconds(20));
        assertThat(calculator.delayForAttempt(3)).isEqualTo(Duration.ofSeconds(40));
        assertThat(calculator.delayForAttempt(4)).isEqualTo(Duration.ofSeconds(80));
        assertThat(calculator.delayForAttempt(5)).isEqualTo(Duration.ofSeconds(160));
    }

    @Test
    @DisplayName("delay is capped at maxDelay")
    void delayIsCapped() {
        // 10s * 2^9 = 5120s > 1h, so attempt 10 must be capped
        assertThat(calculator.delayForAttempt(10)).isEqualTo(Duration.ofHours(1));
        assertThat(calculator.delayForAttempt(100)).isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("huge attempt numbers do not overflow")
    void hugeAttemptNumbersDoNotOverflow() {
        assertThat(calculator.delayForAttempt(Integer.MAX_VALUE)).isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("attempt numbers below 1 are rejected")
    void rejectsNonPositiveAttempts() {
        assertThatIllegalArgumentException().isThrownBy(() -> calculator.delayForAttempt(0));
        assertThatIllegalArgumentException().isThrownBy(() -> calculator.delayForAttempt(-1));
    }

    @Test
    @DisplayName("constructor validates its arguments")
    void constructorValidatesArguments() {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new BackoffCalculator(Duration.ZERO, Duration.ofMinutes(1)));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new BackoffCalculator(Duration.ofSeconds(-1), Duration.ofMinutes(1)));
        assertThatIllegalArgumentException().isThrownBy(
                () -> new BackoffCalculator(Duration.ofMinutes(2), Duration.ofMinutes(1)));
    }
}
