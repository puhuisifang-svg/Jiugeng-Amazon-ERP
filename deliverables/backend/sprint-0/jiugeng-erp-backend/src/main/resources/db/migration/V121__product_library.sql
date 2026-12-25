-- Product resources are independent of the mutable development draft.
CREATE TABLE product_library (
 product_id VARCHAR(36) PRIMARY KEY, revision BIGINT NOT NULL,
 document_json MEDIUMTEXT NOT NULL, updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE product_library_event (
 id VARCHAR(36) PRIMARY KEY, product_id VARCHAR(36) NOT NULL, sku_id VARCHAR(36) NOT NULL,
 actor_id VARCHAR(64) NOT NULL, actor_name VARCHAR(200) NOT NULL, revision BIGINT NOT NULL,
 detail VARCHAR(500) NOT NULL, fingerprint VARCHAR(64) NOT NULL, occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(product_id,revision)
);
CREATE TABLE product_library_file (
 id VARCHAR(36) PRIMARY KEY, product_id VARCHAR(36) NOT NULL,
 original_name VARCHAR(250) NOT NULL, media_type VARCHAR(100) NOT NULL, size_bytes BIGINT NOT NULL,
 uploaded_by VARCHAR(64) NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_product_library_file_parent ON product_library_file(product_id);
