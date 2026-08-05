package com.bayarjargal.paymentgateway.domain;

import com.bayarjargal.paymentgateway.domain.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class PaymentStateMachineTest {

    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @CsvSource({
            "CREATED, AUTHORIZED",
            "CREATED, FAILED",
            "AUTHORIZED, CAPTURED",
            "AUTHORIZED, FAILED",
            "CAPTURED, REFUNDED"
    })
    void allowsEveryLegalTransition(PaymentStatus from, PaymentStatus to) {
        assertThat(PaymentStateMachine.canTransition(from, to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @CsvSource({
            // skipping steps
            "CREATED, CAPTURED",
            "CREATED, REFUNDED",
            "AUTHORIZED, REFUNDED",
            // moving backwards
            "AUTHORIZED, CREATED",
            "CAPTURED, CREATED",
            "CAPTURED, AUTHORIZED",
            "CAPTURED, FAILED",
            "REFUNDED, CREATED",
            "REFUNDED, AUTHORIZED",
            "REFUNDED, CAPTURED",
            "REFUNDED, FAILED",
            // resurrecting failures
            "FAILED, CREATED",
            "FAILED, AUTHORIZED",
            "FAILED, CAPTURED",
            "FAILED, REFUNDED"
    })
    void rejectsEveryIllegalTransition(PaymentStatus from, PaymentStatus to) {
        assertThat(PaymentStateMachine.canTransition(from, to)).isFalse();
        assertThatExceptionOfType(InvalidStateTransitionException.class)
                .isThrownBy(() -> PaymentStateMachine.assertTransition(from, to))
                .satisfies(ex -> {
                    assertThat(ex.getFrom()).isEqualTo(from);
                    assertThat(ex.getTo()).isEqualTo(to);
                });
    }

    @ParameterizedTest(name = "{0} -> {0} (self-transition) is rejected")
    @EnumSource(PaymentStatus.class)
    void rejectsSelfTransitions(PaymentStatus status) {
        assertThat(PaymentStateMachine.canTransition(status, status)).isFalse();
    }

    @Test
    @DisplayName("terminal states have no outgoing transitions")
    void terminalStatesHaveNoTargets() {
        assertThat(PaymentStateMachine.allowedTargets(PaymentStatus.FAILED)).isEmpty();
        assertThat(PaymentStateMachine.allowedTargets(PaymentStatus.REFUNDED)).isEmpty();
    }

    @Test
    @DisplayName("allowedTargets exposes the full transition table")
    void allowedTargetsMatchesTable() {
        assertThat(PaymentStateMachine.allowedTargets(PaymentStatus.CREATED))
                .containsExactlyInAnyOrder(PaymentStatus.AUTHORIZED, PaymentStatus.FAILED);
        assertThat(PaymentStateMachine.allowedTargets(PaymentStatus.AUTHORIZED))
                .containsExactlyInAnyOrder(PaymentStatus.CAPTURED, PaymentStatus.FAILED);
        assertThat(PaymentStateMachine.allowedTargets(PaymentStatus.CAPTURED))
                .containsExactly(PaymentStatus.REFUNDED);
    }
}
