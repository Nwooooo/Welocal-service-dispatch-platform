# uni-app 客户端（客户 + 师傅，H5 优先）

本地生活派单平台的移动端：一个 uni-app（Vue 3 + TypeScript）工程，按登录
角色分流到客户界面或师傅界面，复用 `backend/` 的 REST API 与 JWT 角色模型，
没有单独的移动端后端。调度员 / 商户管理员 / 平台管理员仍使用 Web 管理端
（`frontend/`），用这些账号登录移动端会被明确提示并退出，不假装支持。

## 已实现

**客户（CUSTOMER）**

- 服务列表：按区域（碑林 BEILIN / 雁塔 YANTA / 未央 WEIYANG）与分类浏览
  在售服务，价格按后端同一规则展示（区域价优先于基础价）。
- 下单：地址、预约日期时间、加急（+30%）、优惠券码、备注；带
  `Idempotency-Key`，重复点击/重试不会生成重复订单。提交后价格快照冻结。
- 我的订单：按状态筛选、下拉刷新；详情含价格快照明细与状态流水。
- 订单动作：确认完成并评分（1–5 星 + 评价，仅 `COMPLETED`）、改约
  （仅待派单/已派单/已接单）、取消（状态机允许的范围内），均按后端
  `OrderStateMachine` 的合法流转显隐按钮。

**师傅（TECHNICIAN）**

- 我的订单：后端按登录师傅自动过滤，只看派给自己的单；按状态筛选。
- 详情动作（`POST /api/orders/{id}/actions`，与后端状态机一一对应）：
  接单 `ACCEPT`（已派单）→ 出发 `DEPART` → 到达 `ARRIVE` → 开始服务
  `START` → 完成服务 `COMPLETE`；已接单至服务中可异常上报 `EXCEPTION`
  （必填原因，之后等调度员改派或取消）。已派单状态后端不允许异常上报，
  界面也不提供。
- 耗材行展示（`GET /api/orders/{id}/consumables`，接口只给耗材 ID/数量/
  状态，无名称，界面如实标注）。

**共用**

- 登录页：演示账号一键填充；JWT 存 `dispatch-token`（与 Web 管理端同名），
  请求自动带 `Authorization: Bearer …`，401 自动清会话并回登录页。
- 通知列表 + 未读数 + 全部已读（`GET /api/notifications`、
  `POST /api/notifications/read-all`），顶栏带未读角标。
- 角色守卫：未登录回登录页；客户/师傅串访对方页面会被送回自己首页。

## 运行

前置：后端先跑起来（默认 H2 内存库，见仓库根 README），默认
`http://localhost:8080`。

```bash
cd uni-app
npm install
npm run dev:h5        # http://localhost:5174（Web 管理端占 5173）
npm run build:h5      # 产物 dist/build/h5
npm run type-check    # vue-tsc
npm run build:mp-weixin   # 产物 dist/build/mp-weixin（见下方诚实边界）
```

依赖版本说明：`@dcloudio/*` 锁定同一 uni-app Vue3 版本，
`vite` 锁定其 peer 要求的 5.2.8，`vue` 锁定 3.4.21 与 uni-h5 内置
`@vue/shared` 对齐；升级时这三处要一起动。

## 配置后端地址

默认 `http://localhost:8080`。改地址：复制 `.env.example` 为 `.env.local`
并设置 `VITE_API_BASE_URL`（不要带 `/api` 后缀和末尾斜杠，路径里已含
`/api`）。登录页底部会显示当前生效的后端地址，方便排查。

注意 CORS：后端 `SecurityConfig` 默认只允许 `http://localhost:*` 与
`http://127.0.0.1:*` 来源（可通过 `app.cors.allowed-origins` /
`APP_CORS_ALLOWED_ORIGINS` 配置）。H5 从局域网 IP 打开、或后端不在本机
时，浏览器会拦请求，需要先在后端放宽 CORS（不在本目录改动范围内）。
微信小程序/App 端没有浏览器 CORS，但小程序要求请求域名走 HTTPS 并在
公众平台配置合法域名。

## 演示账号

密码均为 `demo1234`（`DemoDataInitializer` 种子数据）：

| 账号 | 角色 | 移动端 |
| --- | --- | --- |
| `customer1` | 客户 CUSTOMER | ✅ 服务/下单/我的订单 |
| `tech1` | 师傅 TECHNICIAN | ✅ 师傅订单与履约动作 |
| `dispatcher1` / `merchant1` / `platform` 等 | 调度/管理员 | ❌ 请用 Web 管理端派单等 |

典型联调路径：`customer1` 下单（待派单）→ Web 管理端 `dispatcher1`
派单给师傅 → `tech1` 接单→出发→到达→开始→完成 → `customer1` 确认评分。

## 诚实边界 / 待办

- **未做微信小程序发布**：`build:mp-weixin` 能编译出产物，但没有小程序
  AppID、没有配置合法请求域名、没有在微信开发者工具/真机验证过，
  不能声称可上线。App（App-Plus）端未配置、未验证。
- **移动端未接在线支付**：下单即生成待派单订单，金额是价格快照。
  后端另有支付接口（`/api/payments/**`，含 Mock 渠道）由并行工作新增，
  移动端尚未集成、未验证；不要在对外演示里说移动端已接支付。
- **未接 refresh token**：后端登录响应已带 `refreshToken` 并提供
  `/api/auth/refresh`，移动端暂未使用，access token 过期（401）直接回
  登录页重新登录。
- **无推送**：通知是进页面拉取（后端有 WebSocket/SMS Mock，移动端未接
  实时推送，也没有订阅消息/个推等通道）。
- **无地图/定位/导航**：地址是纯文本；区域是三个固定区域码的单选，
  不是地理围栏。师傅端没有一键导航、没有轨迹。
- **无图片上传**：完工拍照、异常举证后端无接口，未做假按钮。
- **API 缺口（后端暂不支持，移动端因此没做）**：
  - 订单详情里师傅/客户只有 ID，没有姓名电话（订单接口不返回，
    客户也无权调 `/api/catalog/customers`）；耗材只有 ID 无名称。
  - 没有服务详情接口（描述、图片、销量），列表字段即全部信息。
  - 没有优惠券列表/校验接口，只能手输券码，错误在提交时由后端报错。
  - 订单列表无分页参数（后端固定返回最近 200 条），移动端未做无限滚动。
  - 无注册/找回密码接口，账号只能由种子数据或管理员创建。
  - 区域列表无接口，前端写死三个种子区域码；新增区域需改
    `src/utils/format.ts` 的 `REGIONS`。
- 本目录实现时构建与类型检查已通过（`build:h5`、`build:mp-weixin`、
  `type-check`），但未在真机/小程序环境运行验证；后端接口契约按
  Controller 源码与 Web 管理端调用方式核对。
