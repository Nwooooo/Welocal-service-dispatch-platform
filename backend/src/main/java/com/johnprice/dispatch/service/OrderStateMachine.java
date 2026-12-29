package com.johnprice.dispatch.service;

import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.OrderStatus;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.johnprice.dispatch.domain.OrderStatus.ACCEPTED;
import static com.johnprice.dispatch.domain.OrderStatus.ARRIVED;
import static com.johnprice.dispatch.domain.OrderStatus.ASSIGNED;
import static com.johnprice.dispatch.domain.OrderStatus.CANCELLED;
import static com.johnprice.dispatch.domain.OrderStatus.COMPLETED;
import static com.johnprice.dispatch.domain.OrderStatus.CONFIRMED;
import static com.johnprice.dispatch.domain.OrderStatus.EN_ROUTE;
import static com.johnprice.dispatch.domain.OrderStatus.EXCEPTION;
import static com.johnprice.dispatch.domain.OrderStatus.IN_SERVICE;
import static com.johnprice.dispatch.domain.OrderStatus.PENDING_DISPATCH;

/**
 * The order lifecycle as data, not scattered if/else.
 *
 * <p>Every status change in the system goes through {@link #assertTransition};
 * illegal moves (e.g. completing an order that was never dispatched, or
 * cancelling a confirmed order) fail fast with 409 instead of corrupting
 * fulfilment and settlement data. The table is also the documentation: read it
 * top to bottom and you know the whole business flow.
 */
@Component
public class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        TRANSITIONS.put(PENDING_DISPATCH, EnumSet.of(ASSIGNED, CANCELLED));
        // Re-dispatch keeps ASSIGNED -> ASSIGNED (technician changes, status does not).
        TRANSITIONS.put(ASSIGNED, EnumSet.of(ASSIGNED, ACCEPTED, PENDING_DISPATCH, CANCELLED));
        TRANSITIONS.put(ACCEPTED, EnumSet.of(EN_ROUTE, EXCEPTION, CANCELLED));
        TRANSITIONS.put(EN_ROUTE, EnumSet.of(ARRIVED, EXCEPTION, CANCELLED));
        TRANSITIONS.put(ARRIVED, EnumSet.of(IN_SERVICE, EXCEPTION, CANCELLED));
        TRANSITIONS.put(IN_SERVICE, EnumSet.of(COMPLETED, EXCEPTION));
        TRANSITIONS.put(COMPLETED, EnumSet.of(CONFIRMED));
        TRANSITIONS.put(EXCEPTION, EnumSet.of(PENDING_DISPATCH, ASSIGNED, CANCELLED));
        TRANSITIONS.put(CONFIRMED, EnumSet.noneOf(OrderStatus.class));
        TRANSITIONS.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    public boolean canTransition(OrderStatus from, OrderStatus to) {
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public void assertTransition(OrderStatus from, OrderStatus to) {
        if (!canTransition(from, to)) {
            throw BusinessException.conflict(
                    "illegal order status transition: " + from + " -> " + to);
        }
    }

    public Set<OrderStatus> allowedFrom(OrderStatus from) {
        return TRANSITIONS.getOrDefault(from, Set.of());
    }
}
