# Local Service Dispatch Platform

**A dispatch platform for local services (housekeeping, repair, cleaning):
orders, regional pricing with frozen snapshots, rule-based dispatch,
technician fulfilment, consumable inventory and merchant settlement.**

Built by **John Price** — Remote Full-Stack Developer & Project Delivery
Specialist. Complex business systems | Java / Spring Boot / Vue / React /
AI Agent. This is a portfolio flagship demonstrating a complete business loop
and its engineering guards, not a tutorial CRUD app.

> **Status:** runnable MVP, local run only. There is no public online demo
> yet; run it with the commands below. All data is fictional seed data.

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

## Tech stack

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.4, Spring Security (JWT), MyBatis-Plus |
| Frontend | Vue 3, TypeScript, Element Plus, Pinia, ECharts, Vite |
| Data | MySQL 8 + Redis + RabbitMQ (docker profile); H2 in MySQL mode for zero-dependency local demo |
| Realtime | WebSocket (STOMP) order-status push; persisted in-app notifications are the reliable channel |
| Integrations | SMS / map behind gateway interfaces with mock implementations |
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
state machine, tenant isolation + idempotency, price snapshot.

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
cd backend && mvn test          # state machine, dispatch conflicts,
                                # inventory exactly-once, tenant isolation,
                                # idempotency, price snapshot, auth API
cd frontend && npm run build    # vue-tsc typecheck + production bundle
```

## Known boundaries (honest list)

- No public deployment yet; screenshots/online demo come after hosting.
- uni-app customer/technician clients are planned, not built — see
  [`uni-app/README.md`](uni-app/README.md). The REST API already covers them.
- SMS and map providers are mocks behind interfaces; swap in real providers
  without touching business code.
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

本地运行与演示账号见上方英文部分。当前为可运行 MVP，尚未部署公网演示；
uni-app 移动端为规划项，接口已就绪。

## License

MIT — see [LICENSE](LICENSE).
