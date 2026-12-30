-- Portable DDL for H2 (MySQL mode, default demo) and MySQL 8 (docker profile).
-- No foreign keys on purpose: tenant isolation and referential rules live in the
-- service layer so the same schema works for sharding later; unique constraints
-- below are the real guards against duplicate dispatch/deduction/idempotency rows.

CREATE TABLE IF NOT EXISTS tenant (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(128) NOT NULL,
    status      VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS app_user (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id     BIGINT       NOT NULL,
    username      VARCHAR(64)  NOT NULL UNIQUE,
    password_hash VARCHAR(128) NOT NULL,
    display_name  VARCHAR(64)  NOT NULL,
    role          VARCHAR(32)  NOT NULL,
    phone         VARCHAR(32),
    status        VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS service_category (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    sort_no    INT          NOT NULL DEFAULT 0,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS service_item (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id        BIGINT        NOT NULL,
    category_id      BIGINT        NOT NULL,
    name             VARCHAR(128)  NOT NULL,
    skill_code       VARCHAR(64)   NOT NULL,
    base_price       DECIMAL(12,2) NOT NULL,
    duration_minutes INT           NOT NULL DEFAULT 60,
    status           VARCHAR(32)   NOT NULL DEFAULT 'ON_SALE',
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS region_price (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id       BIGINT        NOT NULL,
    service_item_id BIGINT        NOT NULL,
    region_code     VARCHAR(64)   NOT NULL,
    price           DECIMAL(12,2) NOT NULL,
    UNIQUE (tenant_id, service_item_id, region_code)
);

CREATE TABLE IF NOT EXISTS coupon (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id   BIGINT        NOT NULL,
    code        VARCHAR(64)   NOT NULL,
    amount      DECIMAL(12,2) NOT NULL,
    min_amount  DECIMAL(12,2) NOT NULL DEFAULT 0,
    status      VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE',
    UNIQUE (tenant_id, code)
);

CREATE TABLE IF NOT EXISTS technician (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id   BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL UNIQUE,
    region_code VARCHAR(64)  NOT NULL,
    rating      DECIMAL(3,2) NOT NULL DEFAULT 5.00,
    status      VARCHAR(32)  NOT NULL DEFAULT 'AVAILABLE',
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS technician_skill (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id     BIGINT      NOT NULL,
    technician_id BIGINT      NOT NULL,
    skill_code    VARCHAR(64) NOT NULL,
    UNIQUE (technician_id, skill_code)
);

CREATE TABLE IF NOT EXISTS service_order (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id         BIGINT        NOT NULL,
    order_no          VARCHAR(64)   NOT NULL UNIQUE,
    customer_id       BIGINT        NOT NULL,
    service_item_id   BIGINT        NOT NULL,
    service_name      VARCHAR(128)  NOT NULL,
    region_code       VARCHAR(64)   NOT NULL,
    address           VARCHAR(255)  NOT NULL,
    scheduled_start   TIMESTAMP     NOT NULL,
    scheduled_end     TIMESTAMP     NOT NULL,
    urgent            BOOLEAN       NOT NULL DEFAULT FALSE,
    status            VARCHAR(32)   NOT NULL,
    technician_id     BIGINT,
    -- price snapshot: frozen at order creation, later price edits never rewrite history
    unit_price        DECIMAL(12,2) NOT NULL,
    urgent_fee        DECIMAL(12,2) NOT NULL DEFAULT 0,
    discount_amount   DECIMAL(12,2) NOT NULL DEFAULT 0,
    total_amount      DECIMAL(12,2) NOT NULL,
    pricing_detail    VARCHAR(512)  NOT NULL,
    coupon_code       VARCHAR(64),
    remark            VARCHAR(512),
    rating            INT,
    rating_comment    VARCHAR(512),
    payment_status    VARCHAR(32)   NOT NULL DEFAULT 'UNPAID',
    paid_amount       DECIMAL(12,2),
    payment_channel   VARCHAR(32),
    paid_at           TIMESTAMP,
    version           INT           NOT NULL DEFAULT 0,
    created_at        TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS order_status_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id   BIGINT      NOT NULL,
    order_id    BIGINT      NOT NULL,
    from_status VARCHAR(32),
    to_status   VARCHAR(32) NOT NULL,
    operator_id BIGINT      NOT NULL,
    operator_role VARCHAR(32) NOT NULL,
    reason      VARCHAR(512),
    created_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS consumable (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id  BIGINT        NOT NULL,
    name       VARCHAR(128)  NOT NULL,
    unit       VARCHAR(32)   NOT NULL DEFAULT 'pcs',
    stock_qty  INT           NOT NULL DEFAULT 0,
    version    INT           NOT NULL DEFAULT 0,
    created_at TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS service_consumable (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id       BIGINT NOT NULL,
    service_item_id BIGINT NOT NULL,
    consumable_id   BIGINT NOT NULL,
    qty             INT    NOT NULL DEFAULT 1,
    UNIQUE (service_item_id, consumable_id)
);

CREATE TABLE IF NOT EXISTS order_consumable (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id     BIGINT      NOT NULL,
    order_id      BIGINT      NOT NULL,
    consumable_id BIGINT      NOT NULL,
    qty           INT         NOT NULL,
    status        VARCHAR(32) NOT NULL DEFAULT 'PLANNED',
    UNIQUE (order_id, consumable_id)
);

CREATE TABLE IF NOT EXISTS idempotency_record (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id     BIGINT      NOT NULL,
    idem_key      VARCHAR(128) NOT NULL,
    endpoint      VARCHAR(128) NOT NULL,
    resource_id   BIGINT,
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (tenant_id, idem_key, endpoint)
);

CREATE TABLE IF NOT EXISTS notification (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    title      VARCHAR(128) NOT NULL,
    content    VARCHAR(512) NOT NULL,
    biz_type   VARCHAR(64),
    biz_id     BIGINT,
    read_flag  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS settlement_statement (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id        BIGINT        NOT NULL,
    period_start     TIMESTAMP     NOT NULL,
    period_end       TIMESTAMP     NOT NULL,
    order_count      INT           NOT NULL DEFAULT 0,
    gross_amount     DECIMAL(14,2) NOT NULL DEFAULT 0,
    platform_fee     DECIMAL(14,2) NOT NULL DEFAULT 0,
    technician_income DECIMAL(14,2) NOT NULL DEFAULT 0,
    status           VARCHAR(32)   NOT NULL DEFAULT 'GENERATED',
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS settlement_line (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id        BIGINT        NOT NULL,
    statement_id     BIGINT        NOT NULL,
    order_id         BIGINT        NOT NULL,
    order_no         VARCHAR(64)   NOT NULL,
    technician_id    BIGINT,
    gross_amount     DECIMAL(12,2) NOT NULL,
    platform_fee     DECIMAL(12,2) NOT NULL,
    technician_income DECIMAL(12,2) NOT NULL,
    UNIQUE (statement_id, order_id)
);

CREATE TABLE IF NOT EXISTS payment_transaction (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id        BIGINT        NOT NULL,
    order_id         BIGINT        NOT NULL,
    order_no         VARCHAR(64)   NOT NULL,
    channel          VARCHAR(32)   NOT NULL,
    out_trade_no     VARCHAR(64)   NOT NULL UNIQUE,
    channel_trade_no VARCHAR(128),
    amount           DECIMAL(12,2) NOT NULL,
    status           VARCHAR(32)   NOT NULL DEFAULT 'CREATED',
    callback_digest  VARCHAR(128),
    reconcile_status VARCHAR(32)   NOT NULL DEFAULT 'UNCHECKED',
    paid_at          TIMESTAMP,
    refunded_at      TIMESTAMP,
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS audit_log (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id     BIGINT      NOT NULL DEFAULT 0,
    operator_id   BIGINT,
    operator_role VARCHAR(32),
    action        VARCHAR(64) NOT NULL,
    target_type   VARCHAR(64),
    target_id     VARCHAR(128),
    detail        VARCHAR(512),
    client_ip     VARCHAR(64),
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);
