package com.johnprice.dispatch;

import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.OrderStatus;
import com.johnprice.dispatch.service.OrderStateMachine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStateMachineTest {

    private final OrderStateMachine machine = new OrderStateMachine();

    @Test
    void happyPathTransitionsAreLegal() {
        assertTrue(machine.canTransition(OrderStatus.PENDING_DISPATCH, OrderStatus.ASSIGNED));
        assertTrue(machine.canTransition(OrderStatus.ASSIGNED, OrderStatus.ACCEPTED));
        assertTrue(machine.canTransition(OrderStatus.ACCEPTED, OrderStatus.EN_ROUTE));
        assertTrue(machine.canTransition(OrderStatus.EN_ROUTE, OrderStatus.ARRIVED));
        assertTrue(machine.canTransition(OrderStatus.ARRIVED, OrderStatus.IN_SERVICE));
        assertTrue(machine.canTransition(OrderStatus.IN_SERVICE, OrderStatus.COMPLETED));
        assertTrue(machine.canTransition(OrderStatus.COMPLETED, OrderStatus.CONFIRMED));
        assertDoesNotThrow(() -> machine.assertTransition(
                OrderStatus.EXCEPTION, OrderStatus.ASSIGNED));
    }

    @Test
    void illegalTransitionsAreRejectedWith409() {
        // Cannot complete an order that was never dispatched.
        assertFalse(machine.canTransition(OrderStatus.PENDING_DISPATCH, OrderStatus.COMPLETED));
        // Cannot cancel after customer confirmation (settlement already possible).
        assertFalse(machine.canTransition(OrderStatus.CONFIRMED, OrderStatus.CANCELLED));
        // Cannot skip fulfilment steps.
        assertFalse(machine.canTransition(OrderStatus.ACCEPTED, OrderStatus.IN_SERVICE));
        // Terminal states stay terminal.
        assertFalse(machine.canTransition(OrderStatus.CANCELLED, OrderStatus.ASSIGNED));

        BusinessException e = assertThrows(BusinessException.class, () ->
                machine.assertTransition(OrderStatus.PENDING_DISPATCH, OrderStatus.CONFIRMED));
        assertEquals(409, e.getCode());
    }
}
