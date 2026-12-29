# uni-app mobile clients (planned, not yet implemented)

This directory is a placeholder for the two uni-app H5 clients. They are
**not built yet** — this README records the intended scope so the roadmap is
honest about what exists today (web admin + REST API) versus what comes next.

## Planned clients

1. **Customer client** — browse services by region, place an order with the
   same price-snapshot rules, track fulfilment status, confirm and rate.
2. **Technician client** — assigned orders, accept / depart / arrive / start /
   complete / exception actions, in-app notifications.

Both will reuse the existing REST API (`/api/orders`, `/api/catalog`,
`/api/notifications`) with the same JWT + role model; no separate backend is
planned. The web admin already exercises every endpoint these clients need.

## Why later

The flagship proof is the business loop and its engineering guards
(state machine, dispatch conflicts, tenant isolation, idempotency, inventory).
Mobile shells add presentation, not new business rules, so they follow after
the web flow is reviewed.
