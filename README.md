# Local Service Dispatch Platform

**A dispatch platform for local services (housekeeping, repair, cleaning):
orders, regional pricing with frozen snapshots, rule-based dispatch,
technician fulfilment, consumable inventory and merchant settlement.**

Built by **John Price** — Remote Full-Stack Developer & Project Delivery
Specialist. Complex business systems | Java / Spring Boot / Vue / React /
AI Agent. This is a portfolio flagship demonstrating a complete business loop
and its engineering guards, not a tutorial CRUD app.

> **Status:** commercialization round 1 complete — payment adapter layer,
> security hardening, uni-app client and production deployment docs added on
> top of the runnable MVP. Still no public online demo; all data is fictional
> seed data, and payment/SMS/map run on mocks until real credentials are
> configured (see "Known boundaries").

## What it proves

- A full order lifecycle as an explicit **state machine** with audit logs —
  illegal transitions are rejected, not silently absorbed.
- **Multi-tenant isolation at the SQL layer** (MyBatis-Plus tenant
  interceptor + ownership checks), five RBAC roles.
- **Price snapshots**: region price, urgent fee and coupon are frozen onto
  the order with a human-readable rule trace; later price edits never rewrite
  history or settlement.
- **Dispatch rules**: region + skill hard filters, schedule-overlap
  exclusion, least-loaded wins; manual re-assignment re-checks conflicts.
- **Exactly-once effects**: idempotency keys for order creation, conditional
  status flips for consumable deduction/restore, optimistic locking on orders.
- **Settlement** from frozen snapshots with per-line platform fee / technician
  income split and Excel export.
- **Payment adapter layer**: `PaymentGateway` interface with a signed-callback
  mock channel, idempotent callback handling, reconciliation fields, and
  WeChat Pay / Alipay configuration reserved (selecting a real channel
  without an implementation fails fast at startup).
- **Security hardening**: login throttling with lockout, rotating refresh
  tokens, password policy on change, audit log for login/payment events,
  masked phone numbers in logs, configurable CORS/WebSocket origins, and
  demo seeding that can be switched off (`APP_DEMO_ENABLED=false`) so
  production never creates public weak-password accounts.
- **uni-app client** (customer + technician, H5 build verified) reusing the
  same REST API and JWT model.

## Tech stack

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.4, Spring Security (JWT), MyBatis-Plus |
| Frontend | Vue 3, TypeScript, Element Plus, Pinia, ECharts, Vite |
| Data | MySQL 8 + Redis + RabbitMQ (docker profile); H2 in MySQL mode for zero-dependency local demo |
| Realtime | WebSocket (STOMP) order-status push; persisted in-app notifications are the reliable channel |
| Integrations | Payment / SMS / map behind gateway interfaces; config-selected mocks, real-provider config reserved |
| Mobile | uni-app (Vue 3 + TS), H5 first, WeChat mini-program build target present |
| Delivery | Docker Compose, GitHub Actions CI (backend tests + frontend build + image builds) |

## Run locally

### Option A — zero external services (fastest)

```bash
# terminal 1: backend on H2, demo data seeded automatically
cd backend && mvn spring-boot:run

# terminal 2: frontend dev server (proxies /api to :8080)
cd frontend && npm install && npm run dev
# open http://localhost:5173
```

### Option B — full stack with Docker

```bash
docker compose up --build
# frontend http://localhost:5173 · backend http://localhost:8080
# MySQL :3306 · Redis :6379 · RabbitMQ management :15672
```

### Demo accounts (password `demo1234` for all)

| Username | Role | Tenant |
|---|---|---|
| `platform` | Platform admin (cross-tenant, demo reset) | platform |
| `merchant1` | Merchant admin | 安心到家 |
| `dispatcher1` | Dispatcher | 安心到家 |
| `tech1` / `tech2` / `tech3` | Technicians | 安心到家 |
| `customer1` / `customer2` | Customers | 安心到家 |
| `merchant2` / `dispatcher2` / `tech4` / `customer3` | Second merchant (tenant-isolation demo) | 快修到家 |

Try the 3-minute path: log in as `dispatcher1` → dispatch board → open the
pending deep-cleaning order → auto-dispatch → log in as the assigned
technician → accept/depart/arrive/start/complete → log in as the customer →
confirm with a rating → log in as `merchant1` → generate a settlement
statement and export Excel. Then log in as `dispatcher2` and confirm the
first merchant's orders are invisible.

## Architecture

```
frontend (Vue 3 SPA) ──REST /api──▶ Spring Boot
                                      ├─ security: JWT filter → TenantContext → RBAC
                                      ├─ service: order state machine, pricing,
                                      │           dispatch, inventory, settlement
                                      ├─ MyBatis-Plus: tenant interceptor,
                                      │           optimistic locker, pagination
                                      ├─ adapters: SmsGateway / MapGateway (mock)
                                      └─ MySQL / H2 · Redis · RabbitMQ · WebSocket
```

Key design decisions are recorded as ADRs in [`docs/adr/`](docs/adr/):
state machine, tenant isolation + idempotency, price snapshot,
commercialization defaults. Commercialization documents:
[`docs/commercialization-audit.md`](docs/commercialization-audit.md) (P0/P1/P2
gap audit), [`docs/business-model.md`](docs/business-model.md) (pricing and
monetization, figures labeled as assumptions),
[`docs/deployment.md`](docs/deployment.md) (production compose, env vars,
backup/restore, monitoring).

## Three hard problems, and how they are solved

1. **Concurrent dispatch double-booking a technician.**
   Candidate selection filters by region and skill, excludes anyone with an
   overlapping occupying order, then picks least-loaded. Manual assignment
   re-runs the same conflict check inside the transaction, and the order row
   carries an optimistic-lock version so two dispatchers cannot silently
   overwrite each other.
2. **Retries creating duplicate orders or double-deducting stock.**
   Order creation accepts an `Idempotency-Key` backed by a unique constraint;
   replays return the original order. Consumable lines flip
   `PLANNED → DEDUCTED → RESTORED` with conditional updates, so a retried
   deduction matches zero rows. Cancel/exception restores stock exactly once.
3. **Price changes corrupting history.**
   The resolved price and its rule trace are copied onto the order at
   creation. Settlement reads only frozen snapshots, rounds the platform fee
   per line, and gives the technician the remainder — statements are
   reproducible and auditable line by line.

## Tests

```bash
cd backend && mvn test          # 16 tests: state machine, dispatch conflicts,
                                # inventory exactly-once, tenant isolation,
                                # idempotency, price snapshot, auth API,
                                # payment callback idempotency/signature,
                                # refresh rotation, login throttling
cd frontend && npm run build    # vue-tsc typecheck + production bundle
cd uni-app && npm run build:h5  # uni-app H5 bundle
```

## Known boundaries (honest list)

- No public deployment yet; screenshots/online demo come after hosting.
- Payment runs on a **mock channel** (signed callbacks, no real money).
  WeChat Pay / Alipay are configuration-reserved behind `PaymentGateway`;
  the real implementations require merchant onboarding first.
- SMS and map providers are config-selected mocks; configuring a real
  provider without a bundled implementation fails fast instead of silently
  dropping messages. See [`docs/deployment.md`](docs/deployment.md).
- No merchant self-service onboarding or subscription billing yet — the
  audit ([`docs/commercialization-audit.md`](docs/commercialization-audit.md))
  grades these P0 for charging money and sequences them next.
- Redis/RabbitMQ run in the docker profile; the default demo profile uses
  in-process notification delivery so it runs anywhere with only a JDK.
- Concurrent first-time requests with the same idempotency key: the loser
  hits the unique constraint and must retry (documented in ADR 0002).
- Demo credentials and the default JWT secret are for local evaluation only.

## 中文说明

面向家政、维修、保洁等本地服务的派单平台：客户下单时按区域价/基础价、
加急费、优惠券算价并**冻结价格快照**；调度员可自动派单（区域+技能过滤、
时间冲突排除、负载最低优先）或手动改派（同样校验冲突）；师傅接单、出发、
到达、开始、完成、异常上报全程走**状态机 + 审计流水**；开始服务扣减耗材
库存，取消/异常自动回滚且**不重复扣减**；客户确认后进入对账，平台费与
师傅收入按快照拆分并可导出 Excel。多商户数据隔离在 SQL 层强制执行，
五类角色（平台管理员/商户管理员/调度员/师傅/客户）权限分明；下单支持
幂等键，订单带乐观锁。站内通知落库可靠送达，WebSocket 做实时推送，
短信/地图为可替换的 Mock 适配器。

本地运行与演示账号见上方英文部分。商业化第一轮已完成：支付适配层
（Mock 渠道 + 签名回调幂等 + 对账字段，微信/支付宝配置预留）、安全加固
（登录限流锁定、刷新令牌轮换、密码策略、审计日志、日志脱敏、演示种子
可关闭）、uni-app 客户/师傅端（H5 构建通过）、生产部署与备份文档、
商业模式与差距审计文档。尚未部署公网演示；真实支付/短信/地图需商户
资质与密钥后接入，商户自助入驻与订阅计费为下一轮 P0。

## License

MIT — see [LICENSE](LICENSE).
