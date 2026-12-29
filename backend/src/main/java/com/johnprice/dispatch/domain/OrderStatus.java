package com.johnprice.dispatch.domain;

public enum OrderStatus {
    /** Created, waiting for dispatch. */
    PENDING_DISPATCH,
    /** Technician assigned, waiting for acceptance. */
    ASSIGNED,
    /** Technician accepted, not yet departed. */
    ACCEPTED,
    EN_ROUTE,
    ARRIVED,
    IN_SERVICE,
    /** Technician finished, waiting for customer confirmation. */
    COMPLETED,
    /** Customer confirmed (and may rate). Terminal for settlement. */
    CONFIRMED,
    /** Technician reported an exception; dispatcher must re-dispatch or cancel. */
    EXCEPTION,
    CANCELLED
}
