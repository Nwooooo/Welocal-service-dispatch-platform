# ADR 0002: Tenant isolation at the SQL layer, idempotency at the constraint layer

## Context

Multi-merchant data must never leak across tenants, and order creation must
survive double-clicks and client retries without creating twins.

## Decision

- **Tenant isolation:** the JWT carries `tenantId`; a request-scoped
  `TenantContext` feeds a MyBatis-Plus tenant interceptor that appends
  `tenant_id = ?` to reads/updates/deletes on tenant tables. Platform admins
  (tenant 0) run unscoped by design. Single-row access additionally checks
  ownership in the service layer and returns 404 (not 403) across tenants so
  existence is not leaked. Inserts set `tenant_id` explicitly because seed
  and platform operations create rows for other tenants.
- **Idempotency:** `POST /api/orders` accepts an `Idempotency-Key` header.
  A record table with a unique constraint on `(tenant_id, idem_key, endpoint)`
  maps the key to the created order; replays return the original order.
- **Exactly-once inventory:** consumable lines flip `PLANNED -> DEDUCTED`
  (and `DEDUCTED -> RESTORED`) via conditional updates, so retries match zero
  rows instead of deducting twice.

## Consequences

- Isolation does not depend on every developer remembering a WHERE clause.
- The unique constraint, not application timing, is the hard guard.
- Known limit: two truly concurrent first-time requests with the same key can
  race; the loser hits the unique constraint and must retry to fetch the
  winner's order. A production hardening step is catching that violation and
  returning the existing order in the same request.
