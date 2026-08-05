-- Core payment tables: payments, merchant webhook configuration and the
-- outbox-style webhook delivery queue.

CREATE TABLE payments (
    id              UUID PRIMARY KEY,
    merchant_id     VARCHAR(64)  NOT NULL,
    amount_minor    BIGINT       NOT NULL CHECK (amount_minor > 0),
    currency        VARCHAR(3)   NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    description     VARCHAR(255),
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_payments_merchant_id ON payments (merchant_id, created_at DESC);
CREATE INDEX idx_payments_status ON payments (status);

CREATE TABLE merchant_webhook_configs (
    merchant_id     VARCHAR(64)  PRIMARY KEY,
    endpoint_url    VARCHAR(512) NOT NULL,
    secret          VARCHAR(128),
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL
);

CREATE TABLE webhook_deliveries (
    id              UUID PRIMARY KEY,
    payment_id      UUID         NOT NULL REFERENCES payments (id),
    merchant_id     VARCHAR(64)  NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    payload         TEXT         NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ  NOT NULL,
    last_error      VARCHAR(512),
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_webhook_deliveries_due
    ON webhook_deliveries (status, next_attempt_at)
    WHERE status = 'PENDING';
