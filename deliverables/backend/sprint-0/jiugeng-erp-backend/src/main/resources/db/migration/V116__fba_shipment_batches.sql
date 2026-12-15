CREATE TABLE dashboard_fba_batch (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 customer_id VARCHAR(36) NOT NULL,
 name VARCHAR(128) NOT NULL,
 details MEDIUMTEXT NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 created_by VARCHAR(36) NOT NULL,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT fk_fba_shipment_customer FOREIGN KEY(customer_id) REFERENCES customer(id)
);
ALTER TABLE dashboard_today_shipment ADD COLUMN shipment_type VARCHAR(16) NOT NULL DEFAULT 'DOMESTIC';
ALTER TABLE dashboard_today_shipment ADD COLUMN fba_batch_id VARCHAR(36) NULL;
ALTER TABLE dashboard_today_shipment ADD COLUMN fba_line MEDIUMTEXT NULL;
ALTER TABLE dashboard_today_shipment ADD CONSTRAINT fk_today_fba_batch FOREIGN KEY(fba_batch_id) REFERENCES dashboard_fba_batch(id);
ALTER TABLE dashboard_pending_shipment ADD COLUMN shipment_type VARCHAR(16) NOT NULL DEFAULT 'DOMESTIC';
ALTER TABLE dashboard_pending_shipment ADD COLUMN fba_batch_id VARCHAR(36) NULL;
ALTER TABLE dashboard_pending_shipment ADD COLUMN fba_line MEDIUMTEXT NULL;
ALTER TABLE dashboard_pending_shipment ADD CONSTRAINT fk_pending_fba_batch FOREIGN KEY(fba_batch_id) REFERENCES dashboard_fba_batch(id);
ALTER TABLE dashboard_shipment_dispatch ADD COLUMN shipment_type VARCHAR(16) NOT NULL DEFAULT 'DOMESTIC';
ALTER TABLE dashboard_shipment_dispatch ADD COLUMN fba_snapshot MEDIUMTEXT NULL;
CREATE INDEX idx_today_fba_batch ON dashboard_today_shipment(fba_batch_id,status,ship_date);
CREATE INDEX idx_pending_fba_batch ON dashboard_pending_shipment(fba_batch_id,status,planned_ship_date);
