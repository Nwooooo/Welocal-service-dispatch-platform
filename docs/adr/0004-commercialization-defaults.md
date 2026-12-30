# ADR 0004: Commercialization defaults — subscription first, adapters before channels, monolith stays

Status: accepted as working defaults, 2026-12-30. Revisit when pilot
merchant data contradicts an assumption. Companion documents:
`docs/commercialization-audit.md` (gap analysis) and
`docs/business-model.md` (pricing and market assumptions; all numbers
there are hypotheses, not measurements).

## Context

The platform is a runnable MVP with a sound business core (state
machine, tenant isolation, price snapshots, dispatch guards) but no
charging shell: no payments, no merchant self-onboarding, no plan
billing, mock SMS/map, no mobile clients. Turning it into a product
that can charge local-service merchants (housekeeping, repair,
cleaning) forces several sequencing decisions. Each default below
picks the option that (a) reaches a paid pilot fastest, (b) keeps a
one-person team operable, and (c) avoids regulatory exposure that
cannot be undone by refactoring.

## Decisions

### 1. SaaS subscription first, commission later (optional)

Charge merchants a tiered monthly/annual subscription. Per-order
commission is a phase-two option, not the launch model.

- Why: subscription revenue does not require the platform to touch
  customer funds, so it avoids payment-license and "second clearing"
  （二清） risk entirely. It is predictable for both sides and matches
  how small merchants already buy software.
- Alternatives considered: pure commission (rejected for launch —
  needs licensed split-settlement via a payment service-provider
  mode, plus volume before any revenue); subscription + commission
  (kept as a later hybrid once split-settlement is in place).
- Consequence: plan/quota/expiry billing (audit P0-9) outranks
  customer-payment features. The existing
  `app.platform-fee-rate` settlement split stays a bookkeeping
  report, not a funds flow, until commission mode is explicitly
  enabled per tenant.

### 2. Payment adapter layer first, real channels second

Build a `PaymentGateway`-style adapter (create payment, query,
refund, verified callback) with a mock implementation, mirroring the
existing `SmsGateway`/`MapGateway` pattern. Integrate WeChat Pay /
Alipay behind it only after merchant-account / service-provider
qualification is confirmed.

- Why: subscription charging, refunds and reconciliation logic can
  be built and tested against the mock; channel integration then
  becomes a bounded swap instead of a rewrite. Callback idempotency
  and amount-vs-snapshot checks are enforced in our layer, not
  delegated to channel SDKs.
- Alternatives considered: direct WeChat Pay SDK integration in
  business code (rejected — couples order/settlement logic to one
  channel and blocks testing without credentials).
- Consequence: until a real channel lands, charging is offline
  transfer + manual activation, and no online-collection promise is
  made to merchants.

### 3. SMS and map: configuration-selected providers, mock fallback

Provider selection via environment (`APP_SMS_PROVIDER`,
`APP_MAP_PROVIDER`), mock remains the default for local/demo, real
providers (SMS signature/template, map geocoding/distance) plug in
behind the existing gateway interfaces.

- Why: the demo must keep running with zero external accounts,
  while production needs real delivery (dispatch SMS, verification
  codes) and real distance for dispatch ordering. Configuration
  keeps secrets in `.env`, never in code.
- Alternatives considered: hard-wiring one vendor (rejected — vendor
  pricing/qualification changes would force code changes); removing
  mocks (rejected — breaks the zero-dependency demo and CI).
- Consequence: production must fail loudly or warn when a provider
  is still `mock`, so "SMS silently goes to a log file" cannot
  happen unnoticed. SMS sends are recorded and metered per tenant
  for quota/billing.

### 4. Monolith first; no microservice split

Keep the single Spring Boot application and single MySQL database
(with tenant isolation at the SQL layer, ADR 0002). Scale vertically
and add indexes/caching before considering any split.

- Why: expected load is tens of merchants and thousands of orders
  per day at most in year one (assumption, see business model);
  a monolith keeps deployment, backup and debugging within one
  person's capacity. The module boundaries (order, dispatch,
  pricing, inventory, settlement, adapters) already allow a later
  extraction if a real bottleneck appears.
- Alternatives considered: splitting dispatch/notification/payment
  services now (rejected — distributed transactions and ops cost
  with no measured need); per-tenant databases (rejected — migration
  and backup cost per tenant; row-level isolation already tested).
- Consequence: Redis/RabbitMQ stay optional infrastructure (rate
  limiting / async notification when implemented), not load-bearing
  architecture. Revisit only with production metrics showing a
  specific bottleneck.

### 5. Demo and production are separate modes, enforced in code

Demo seeding and the demo-reset endpoint exist only under an
explicit demo mode; production starts clean, requires a non-default
JWT secret, and publishes no database/middleware ports
(`docker-compose.prod.yml`).

- Why: today the seeder runs on any empty database, which would
  plant publicly known admin credentials in production (audit
  P0-1). Mode separation makes the safe path the default path.
- Alternatives considered: documenting "remember to delete demo
  accounts" (rejected — a checklist step is not a control).

## Consequences

- Sequencing is fixed: safety/deployment baseline → merchant
  onboarding + subscription billing → mobile fulfilment → customer
  payments/commission. Feature requests that invert this order need
  an explicit decision, not silent scope creep.
- Every default is falsifiable by pilot data: if merchants refuse
  subscriptions but accept commission, or a single tenant outgrows
  the monolith, this ADR gets superseded rather than quietly
  violated.
- Assumptions stay labelled: pricing, quotas and market sizes live
  in `docs/business-model.md` as hypotheses until interviews and
  pilot renewals replace them with measurements.
