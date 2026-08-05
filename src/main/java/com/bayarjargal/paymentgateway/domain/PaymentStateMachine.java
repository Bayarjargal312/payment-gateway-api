package com.bayarjargal.paymentgateway.domain;

import com.bayarjargal.paymentgateway.domain.exception.InvalidStateTransitionException;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Encodes the payment lifecycle as an explicit transition table.
 *
 * <p>Keeping the rules in one place makes every legal path auditable and turns
 * an illegal API call (e.g. capturing a payment that was never authorized)
 * into a deterministic domain error instead of silent data corruption.
 */
public final class PaymentStateMachine {

    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED_TRANSITIONS = Map.of(
            PaymentStatus.CREATED, EnumSet.of(PaymentStatus.AUTHORIZED, PaymentStatus.FAILED),
            PaymentStatus.AUTHORIZED, EnumSet.of(PaymentStatus.CAPTURED, PaymentStatus.FAILED),
            PaymentStatus.CAPTURED, EnumSet.of(PaymentStatus.REFUNDED),
            PaymentStatus.FAILED, EnumSet.noneOf(PaymentStatus.class),
            PaymentStatus.REFUNDED, EnumSet.noneOf(PaymentStatus.class)
    );

    private PaymentStateMachine() {
        // static utility, no instances
    }

    /**
     * Returns {@code true} when moving from {@code from} to {@code to} is a legal transition.
     */
    public static boolean canTransition(PaymentStatus from, PaymentStatus to) {
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    /**
     * Validates a transition, throwing {@link InvalidStateTransitionException}
     * (mapped to HTTP 409) when the move is not allowed.
     */
    public static void assertTransition(PaymentStatus from, PaymentStatus to) {
        if (!canTransition(from, to)) {
            throw new InvalidStateTransitionException(from, to);
        }
    }

    /**
     * Returns the set of states reachable from the given state.
     */
    public static Set<PaymentStatus> allowedTargets(PaymentStatus from) {
        return Set.copyOf(ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()));
    }
}
