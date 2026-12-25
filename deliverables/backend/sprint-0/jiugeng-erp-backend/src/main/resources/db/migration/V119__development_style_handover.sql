-- ERP-164. The immutable receipt records the accepted evidence. Placement is a separate, one-time step.
CREATE TABLE development_style_handover (
    id VARCHAR(36) PRIMARY KEY,
    project_id VARCHAR(36) NOT NULL,
    style_id VARCHAR(36) NOT NULL,
    design_id VARCHAR(36) NOT NULL,
    sample_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    sku_id VARCHAR(36) NOT NULL,
    sample_image_id VARCHAR(36) NOT NULL,
    request_id VARCHAR(36) NOT NULL UNIQUE,
    actor_id VARCHAR(64) NOT NULL,
    fingerprint VARCHAR(64) NOT NULL,
    receipt_json MEDIUMTEXT NOT NULL,
    sample_location_id VARCHAR(36) NULL UNIQUE,
    location_code VARCHAR(100) NOT NULL DEFAULT '',
    registered_by VARCHAR(64) NULL,
    registered_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (project_id,style_id),
    UNIQUE (project_id,sku_id),
    FOREIGN KEY(project_id) REFERENCES development_project(id)
);
CREATE INDEX idx_handover_product ON development_style_handover(product_id,created_at);
CREATE INDEX idx_handover_pending ON development_style_handover(sample_location_id,created_at);
