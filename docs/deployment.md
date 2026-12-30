# 生产部署指南

配套文件：根目录 `docker-compose.prod.yml`（生产编排）与
`.env.example`（环境变量模板）。本地演示仍用 `docker-compose.yml`，
不要把演示编排直接暴露到公网。

> **上线前必读**：当前代码在空库首次启动时会种子演示账号
> （审计 P0-1）。在该问题修复并复核之前，生产部署只适合受控试点：
> 部署后立即按「上线检查清单」核查并处理演示账号，不得在未处理时
> 对公网开放注册或宣传。

## 架构与端口

```
互联网 ──HTTPS──▶ 反向代理（宿主机 Caddy/Nginx，TLS 终止）
                    │ HTTP（仅本机或内网）
                    ▼
              frontend 容器（nginx，静态资源 + /api、/ws 反代）
                    │ Compose 内部网络
                    ▼
              backend 容器（Spring Boot :8080，不发布端口）
                    ├── mysql:3306   （不发布端口，数据卷持久化）
                    ├── redis:6379   （不发布端口，密码 + AOF）
                    └── rabbitmq:5672（不发布端口，管理 UI 不对外）
```

唯一发布的端口是 frontend 的 `${HTTP_PORT:-80}`。数据库、Redis、
RabbitMQ、后端只在 Compose 内部网络可达；管理操作用
`docker compose exec` 进入容器，或经 SSH 隧道，不要为了方便把
3306/6379/15672 映射到公网。

注：当前代码尚未真正使用 Redis/RabbitMQ（docker profile 会启动
连接配置，但无业务调用）。保留它们是为限流/异步通知预留；若决定
下线，同步删除 compose 服务与后端环境变量即可，不影响现有功能。

## 前置条件

- 一台 Linux 云服务器（建议 2 核 4 GB 起步，假设量级），已装
  Docker Engine 与 Docker Compose v2。
- 一个域名，DNS 解析到服务器；防火墙只放行 22（SSH，建议改端口/
  密钥登录）、80、443。
- 服务器时区与 NTP 正常（订单与结算对时间敏感），默认
  `TZ=Asia/Shanghai`。

## 首次部署

```bash
git clone <仓库地址> dispatch && cd dispatch
cp .env.example .env
# 编辑 .env：替换全部 CHANGE_ME，生成强随机密钥
openssl rand -base64 32   # 每个密码/密钥各生成一份，不要复用

docker compose -f docker-compose.prod.yml --env-file .env up -d --build
docker compose -f docker-compose.prod.yml ps        # 等待全部 healthy
docker compose -f docker-compose.prod.yml logs -f backend
```

要点：

- `MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`REDIS_PASSWORD`、
  `RABBITMQ_PASSWORD`、`APP_JWT_SECRET` 为必填，缺失时 Compose
  直接报错退出（fail-fast），不会用演示默认值启动。
- `APP_JWT_SECRET` 至少 32 个随机字符；它一旦更换，全部已签发
  令牌立即失效（用户需重新登录），轮换要挑低峰并提前通知商家。
- MySQL 数据在命名卷 `dispatch-prod-mysql-data`；`docker compose
  down` 不删数据，`down -v` 会删，生产环境禁止随手执行。
- 首次启动后端会执行 `schema.sql` 建表（`CREATE TABLE IF NOT
  EXISTS`）。表结构版本化迁移（Flyway）是审计 P0-10，落地前每次
  升级都要人工核对 schema 变更，见「升级与回滚」。

## 环境变量清单

### 当前代码实际读取的变量

| 变量 | 必填 | 默认值 | 读取方 | 说明 |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | 是（compose 内写死 `docker`） | — | Spring Boot | 启用 `application-docker.yml`（MySQL/Redis/RabbitMQ） |
| `MYSQL_HOST` | compose 内写死 `mysql` | `mysql` | `application-docker.yml` | 数据库主机 |
| `MYSQL_DATABASE` | 否 | `dispatch` | compose + `application-docker.yml` | 数据库名，首次初始化后改名需手动迁移 |
| `MYSQL_USER` | 否 | `dispatch` | 同上 | 应用数据库账号 |
| `MYSQL_PASSWORD` | **是** | 无 | 同上 | 应用数据库密码 |
| `MYSQL_ROOT_PASSWORD` | **是** | 无 | MySQL 镜像 | root 密码，仅运维与备份使用 |
| `REDIS_HOST` | compose 内写死 `redis` | `redis` | `application-docker.yml` | Redis 主机 |
| `SPRING_DATA_REDIS_PASSWORD` | **是**（compose 由 `REDIS_PASSWORD` 注入） | 无 | Spring relaxed binding → `spring.data.redis.password` | 与 Redis `requirepass` 一致 |
| `REDIS_PASSWORD` | **是** | 无 | compose | Redis 密码，同时注入后端 |
| `RABBITMQ_HOST` | compose 内写死 `rabbitmq` | `rabbitmq` | `application-docker.yml` | RabbitMQ 主机 |
| `RABBITMQ_USER` | 否 | `dispatch` | compose + `application-docker.yml` | RabbitMQ 账号 |
| `RABBITMQ_PASSWORD` | **是** | 无 | 同上 | RabbitMQ 密码 |
| `APP_JWT_SECRET` | **是** | 无（代码内有演示默认值，生产必须覆盖） | relaxed binding → `app.jwt.secret`（`JwtService`） | JWT 签名密钥，≥32 随机字符 |
| `APP_JWT_TTL_HOURS` | 否 | `12` | relaxed binding → `app.jwt.ttl-hours` | 访问令牌有效期（小时） |
| `APP_PLATFORM_FEE_RATE` | 否 | `0.10` | relaxed binding → `app.platform-fee-rate`（`SettlementService`） | 结算平台费率（账面拆分，非定价结论） |
| `JAVA_TOOL_OPTIONS` | 否 | `-Xms256m -Xmx768m` | JVM 自动读取 | 后端镜像 ENTRYPOINT 不展开 `JAVA_OPTS`，故用此变量 |
| `IMAGE_TAG` | 否 | `latest` | compose | 本地构建镜像标签，升级/回滚时用版本号 |
| `HTTP_BIND` / `HTTP_PORT` | 否 | `0.0.0.0` / `80` | compose | frontend 发布地址；有宿主机反代时设 `HTTP_BIND=127.0.0.1` |
| `TZ` | 否 | `Asia/Shanghai` | compose | 容器时区 |

### 预留变量（支付 / 短信 / 地图适配层）

以下变量已由 `docker-compose.prod.yml` 透传、`.env.example` 提供
占位，但**当前代码未必已读取**（适配层本轮实施中）。provider 保持
`none`/`mock` 时其余值可为空；切换真实 provider 前先确认实现已
合并并完成联调。

| 变量 | 说明 |
|---|---|
| `APP_PAYMENT_PROVIDER` | `none`（默认）/ `mock` / `wechat` / `alipay` |
| `APP_SMS_PROVIDER` | `mock`（默认）/ 真实服务商标识（以实现为准） |
| `APP_MAP_PROVIDER` | `mock`（默认）/ 真实服务商标识（以实现为准） |
| `WECHAT_PAY_MCH_ID` / `WECHAT_PAY_APP_ID` | 微信支付商户号 / 应用 ID |
| `WECHAT_PAY_API_V3_KEY` | 微信支付 API v3 密钥 |
| `WECHAT_PAY_PRIVATE_KEY_PATH` | 商户私钥文件在容器内的路径；私钥文件以只读卷挂载，不要把私钥内容写进镜像 |
| `WECHAT_PAY_NOTIFY_URL` | 支付回调地址，必须是公网 HTTPS |
| `ALIPAY_APP_ID` / `ALIPAY_PRIVATE_KEY` / `ALIPAY_PUBLIC_KEY` | 支付宝应用与密钥 |
| `ALIPAY_NOTIFY_URL` | 支付宝回调地址，必须是公网 HTTPS |
| `SMS_ACCESS_KEY_ID` / `SMS_ACCESS_KEY_SECRET` | 短信服务商密钥 |
| `SMS_SIGN_NAME` / `SMS_TEMPLATE_CODE` | 已报备的短信签名与模板 |
| `MAP_API_KEY` | 地图服务商 API Key（注意配额与来源限制） |

密钥管理底线：`.env` 权限 `chmod 600`、不进 git、不发聊天工具；
支付私钥优先文件挂载；人员变动或疑似泄漏时立即轮换全部密钥。

## HTTPS 与反向代理

frontend 容器只提供 HTTP。公网访问必须在前面加 TLS 终止，两种
常见做法：

**做法 A：宿主机 Caddy（自动证书，最省事）**

```caddyfile
dispatch.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

此时 `.env` 设 `HTTP_BIND=127.0.0.1`、`HTTP_PORT=8080`，公网只
暴露 Caddy 的 443（80 用于证书签发与跳转）。

**做法 B：宿主机 Nginx + certbot**

```nginx
server {
    listen 443 ssl http2;
    server_name dispatch.example.com;
    ssl_certificate     /etc/letsencrypt/live/dispatch.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/dispatch.example.com/privkey.pem;

    client_max_body_size 20m;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

注意 WebSocket（`/ws`）需要 Upgrade 头透传：frontend 容器内的
nginx 已处理容器内一跳；宿主机反代这一跳也要透传
`Upgrade`/`Connection` 头（Caddy 默认处理，Nginx 需显式配置），
否则实时推送失效（站内通知仍可用）。

同时建议：HSTS、安全响应头（`X-Content-Type-Options`、
`X-Frame-Options`、CSP）在反代层统一加；证书到期告警纳入监控。

## 备份与恢复

### 定时备份（MySQL 全量）

在宿主机建备份目录并加 crontab（示例：每天 03:30 全量，保留
14 天；频率与留存按商家数据重要性调整）：

```bash
mkdir -p /opt/dispatch/backups
cat > /opt/dispatch/backup.sh <<'EOS'
#!/bin/bash
set -euo pipefail
cd /opt/dispatch/app   # 仓库目录
set -a; . ./.env; set +a
STAMP=$(date +%F-%H%M)
docker compose -f docker-compose.prod.yml exec -T mysql \
  mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" \
  --single-transaction --routines --triggers "$MYSQL_DATABASE" \
  | gzip > "backups/dispatch-$STAMP.sql.gz"
find backups -name 'dispatch-*.sql.gz' -mtime +14 -delete
EOS
chmod +x /opt/dispatch/backup.sh
# crontab -e 添加：
# 30 3 * * * /opt/dispatch/backup.sh >> /opt/dispatch/backups/backup.log 2>&1
```

要求：

- 备份文件同步一份到异地（对象存储或另一台机器），同机备份防不
  住磁盘损坏与误删卷；对象存储开启版本控制更佳。
- 备份脚本失败要告警（监控一节），「以为在备份」是最常见的
  事故形态。
- Redis/RabbitMQ 当前无业务数据，不纳入备份；将来存限流/队列
  数据后重新评估。

### 恢复演练（至少每季度一次，首次上线前必做）

```bash
# 1. 在临时容器/测试库恢复，不要直接覆盖生产库
gunzip -c backups/dispatch-<时间>.sql.gz | \
  docker compose -f docker-compose.prod.yml exec -T mysql \
  mysql -u root -p"$MYSQL_ROOT_PASSWORD" dispatch_restore_test

# 2. 校验：表数量、核心表行数、抽查最近订单与结算单
# 3. 记录演练日期、备份时间点、恢复耗时（RTO 实测值）
```

真实灾难恢复顺序：停 backend → 恢复 MySQL 到目标时间点备份 →
启动 backend → 核对订单/结算数据 → 通知商家数据时间点。RPO
等于备份间隔（每日备份即最多丢一天数据）；商家量上来后评估
开启 MySQL binlog 做增量恢复，或迁云数据库自动备份。

## 升级与回滚

```bash
cd /opt/dispatch/app
./backup.sh   # 升级前先备份，并确认备份文件非空
git fetch && git checkout <目标版本标签>
IMAGE_TAG=<目标版本> docker compose -f docker-compose.prod.yml \
  --env-file .env up -d --build
docker compose -f docker-compose.prod.yml ps
docker compose -f docker-compose.prod.yml logs --tail=100 backend
```

- 用 `IMAGE_TAG` 给每次发布打版本标签（如日期或 git 短哈希），
  旧镜像保留在宿主机，回滚即切回旧标签重启。
- **表结构变更**：Flyway 落地前（审计 P0-10），`schema.sql` 的
  `CREATE TABLE IF NOT EXISTS` 不会修改已有表。涉及加列/改索引
  的版本，必须先人工执行迁移 SQL 并在测试库验证，再升级应用；
  回滚应用前确认旧代码兼容新表结构（优先只做向后兼容的加列）。
- 回滚步骤：`IMAGE_TAG=<旧版本> docker compose ... up -d`（不
  重新 build）；若数据已被新版本写坏，按恢复流程用升级前备份
  还原，并评估数据丢失窗口。
- 升级窗口选商家低峰（清晨派单前或深夜），提前在商家群通知。

## 监控告警建议

最小可用集（单机起步，成本假设见 `docs/business-model.md`）：

| 监控项 | 手段 | 告警阈值（示例） |
|---|---|---|
| 站点可用性 | 外部拨测 HTTPS 首页与登录接口 | 连续 2 次失败 |
| 容器状态 | `docker compose ps` 巡检或 cAdvisor | 容器重启/不健康 |
| 后端错误率/延迟 | 应用日志或 actuator 指标（待接入） | 5xx 占比 >2% 持续 5 分钟 |
| MySQL | 连接数、慢查询、数据卷磁盘 | 磁盘 >80%、慢查询激增 |
| 备份 | 备份脚本退出码 + 文件大小/时间 | 当日无新备份 |
| 短信/支付 | 发送/回调失败计数（适配层落地后） | 失败率突增 |
| 证书 | 反代证书到期检查 | 到期前 14 天 |
| 宿主机 | CPU/内存/磁盘/负载 | 磁盘 >80%、内存持续 >90% |

告警通道先用邮件 + 企业微信/钉钉机器人即可，关键是告警能到达
真人手机。日志已由 compose 做轮转（单文件 10 MB × 5）；需要
跨容器检索时再上日志聚合，注意日志脱敏（审计 P0-4）后再外送。

后端健康检查说明：当前镜像无 curl/wget 且应用无 actuator 依赖，
compose 用 bash TCP 探测 8080 端口。actuator 接入后应改为
`/actuator/health` 并只暴露 health/info，指标端点不对公网开放。

## 上线检查清单

部署与配置：

- [ ] `.env` 全部 `CHANGE_ME` 已替换，`chmod 600`，未进 git
- [ ] `APP_JWT_SECRET` 为 ≥32 位随机值，非代码演示默认值
- [ ] 防火墙只放行 SSH/80/443；3306/6379/5672/15672/8080 公网
      不可达（从外部实际探测验证）
- [ ] HTTPS 可用，HTTP 自动跳转，证书有效期 >30 天
- [ ] `docker compose ps` 全部 healthy，日志无持续报错

数据与账号（审计 P0-1 未修复前逐项人工确认）：

- [ ] 演示账号不存在或已全部停用/改密（逐个尝试 README 账号
      登录验证）
- [ ] demo reset 接口在生产不可用或已确认仅平台管理员且风险
      已接受并记录
- [ ] 平台管理员账号为强口令且仅运维人员持有
- [ ] 首家商家租户与管理员账号已按流程开通并验证数据隔离

备份与恢复：

- [ ] 手动备份成功且文件非空，异地副本已同步
- [ ] 恢复演练完成一次并记录 RTO
- [ ] 定时备份 crontab 已生效，失败告警已配置

业务冒烟（用真实试点商家数据走一遍）：

- [ ] 登录 → 建服务/定价 → 下单 → 自动派单 → 师傅接单到完成
      → 客户确认 → 生成结算单并导出 Excel，全流程通过
- [ ] 跨租户账号看不到对方订单（隔离抽查）
- [ ] 短信/地图 provider 配置与预期一致（mock 时明确知情，
      不对商家承诺短信触达）
- [ ] 支付 provider 配置与预期一致（none/mock 时不对商家
      承诺在线收款）

运营准备：

- [ ] 监控告警能到达手机（人为触发一次测试告警）
- [ ] 服务协议/隐私政策已发布，商家数据处理约定已签署
      （审计 P0-13）
- [ ] 商家支持渠道与故障通知方式已告知试点商家
- [ ] 升级/回滚/恢复步骤已在本机实际演练或至少走读一遍
