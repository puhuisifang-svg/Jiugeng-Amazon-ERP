CREATE TABLE fba_replenishment_plan (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 plan_number VARCHAR(40) NOT NULL UNIQUE,
 name VARCHAR(100) NOT NULL,
 customer_id VARCHAR(36) NOT NULL,
 customer_name VARCHAR(128) NOT NULL,
 plan_date DATE NOT NULL,
 payload MEDIUMTEXT NOT NULL,
 search_text MEDIUMTEXT NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 deleted BOOLEAN NOT NULL DEFAULT FALSE,
 created_by VARCHAR(36) NOT NULL,
 request_key VARCHAR(128) NOT NULL,
 request_hash VARCHAR(64) NOT NULL,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT uk_replenishment_command UNIQUE(created_by,request_key),
 CONSTRAINT fk_replenishment_customer FOREIGN KEY(customer_id) REFERENCES customer(id)
);
CREATE INDEX idx_replenishment_customer_date ON fba_replenishment_plan(customer_id,plan_date);
CREATE INDEX idx_replenishment_updated ON fba_replenishment_plan(deleted,updated_at);
CREATE TABLE fba_replenishment_item (
 plan_id VARCHAR(36) NOT NULL,
 customer_product_id VARCHAR(36) NOT NULL,
 PRIMARY KEY(plan_id,customer_product_id),
 CONSTRAINT fk_replenishment_item_plan FOREIGN KEY(plan_id) REFERENCES fba_replenishment_plan(id)
);
CREATE INDEX idx_replenishment_item_product ON fba_replenishment_item(customer_product_id);
INSERT INTO iam_role_permission(role_id,permission_code) VALUES
 ('ADMIN','replenishment.read'),('ADMIN','replenishment.write'),
 ('ADMIN','replenishment.delete'),('ADMIN','replenishment.export');
