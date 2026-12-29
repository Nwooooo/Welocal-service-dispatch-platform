# ADR 0001: Order lifecycle as an explicit transition table

## Context

Local-service orders move through dispatch, acceptance, travel, service,
completion and confirmation, with cancel/exception branches. Scattering
`if (status == X)` checks across controllers is how illegal moves (complete
before dispatch, cancel after confirmation) leak into production and corrupt
settlement.

## Decision

One `OrderStateMachine` component owns a transition table
(`Map<OrderStatus, Set<OrderStatus>>`). Every status change asserts against
the table, then writes an `order_status_log` audit row with operator, role
and reason. The table doubles as flow documentation.

## Consequences

- Illegal transitions fail fast with HTTP 409 and a readable message.
- New statuses require editing one table plus tests, not hunting conditionals.
- Reschedule is deliberately not a status transition; it is guarded separately
  and still audit-logged.
