-- Each ERP database has its own budget. The provider's shared balance lives in oalur_api.
CREATE TABLE oalur_erp_quota (
    id INT PRIMARY KEY,
    allowance BIGINT NOT NULL,
    consumed BIGINT NOT NULL DEFAULT 0,
    requests BIGINT NOT NULL DEFAULT 0,
    revision BIGINT NOT NULL DEFAULT 0,
    started_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (consumed >= 0 AND consumed <= allowance AND requests >= consumed)
);
INSERT INTO oalur_erp_quota (id, allowance) VALUES (1, 10000);

-- Short leases prevent concurrent callers from spending the last unit twice.
CREATE TABLE oalur_erp_hold (
    ticket VARCHAR(36) PRIMARY KEY,
    expires_at BIGINT NOT NULL
);
