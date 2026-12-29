# ADR 0003: Freeze a price snapshot on every order

## Context

Region prices, urgent fees and coupons change over time. If orders referenced
the live catalogue, editing a price would rewrite historical orders and make
settlement statements impossible to audit.

## Decision

At creation, `PricingService` resolves region price (over base price), urgent
fee (+30%) and coupon discount, then copies unit price, fees, discount, total
and a human-readable rule trace (`pricing_detail`) onto the order. Settlement
reads only these frozen numbers. Platform fee is rounded per line; technician
income is the remainder so cents are never lost.

## Consequences

- Price edits affect new orders only; history and statements stay stable.
- Support can explain any total from the stored rule trace.
- Catalogue changes need no backfill or versioning table for correctness.
