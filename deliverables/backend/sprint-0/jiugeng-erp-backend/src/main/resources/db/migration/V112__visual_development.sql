-- ERP-117: new visual workspace. Historical rows are retained until the scoped reset runbook is executed.
CREATE TABLE development_project (
 id VARCHAR(36) PRIMARY KEY, candidate_id VARCHAR(36) NULL UNIQUE,
 title VARCHAR(300) NOT NULL, owner_id VARCHAR(64) NOT NULL,
 state VARCHAR(24) NOT NULL, stage VARCHAR(24) NOT NULL, revision BIGINT NOT NULL,
 document_json MEDIUMTEXT NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, deleted_at TIMESTAMP NULL
);
CREATE INDEX idx_development_project_updated ON development_project(updated_at,id);
CREATE TABLE development_record (
 id VARCHAR(36) PRIMARY KEY, project_id VARCHAR(36) NOT NULL, kind VARCHAR(24) NOT NULL,
 state VARCHAR(24) NOT NULL, sequence_no INT NOT NULL, document_json MEDIUMTEXT NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(project_id) REFERENCES development_project(id)
);
CREATE INDEX idx_development_record_project ON development_record(project_id,kind,sequence_no);
CREATE TABLE development_command (
 request_id VARCHAR(36) PRIMARY KEY, actor_id VARCHAR(64) NOT NULL, project_id VARCHAR(36) NOT NULL,
 fingerprint VARCHAR(64) NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE development_file (
 id VARCHAR(36) PRIMARY KEY, project_id VARCHAR(36) NOT NULL, actor_id VARCHAR(64) NOT NULL,
 name VARCHAR(255) NOT NULL, category VARCHAR(24) NOT NULL, style_id VARCHAR(36) NULL,
 media_type VARCHAR(100) NOT NULL, size_bytes BIGINT NOT NULL, uploaded_bytes BIGINT NOT NULL DEFAULT 0,
 state VARCHAR(20) NOT NULL, sha256 VARCHAR(64) NULL, preview_id VARCHAR(36) NULL,
 sort_order INT NOT NULL DEFAULT 0, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(project_id) REFERENCES development_project(id)
);
CREATE INDEX idx_development_file_project ON development_file(project_id,state,sort_order);
INSERT INTO iam_role_permission(role_id,permission_code) SELECT role_id,'development.download' FROM iam_role_permission WHERE permission_code='development.read';
INSERT INTO iam_role_permission(role_id,permission_code) SELECT role_id,'development.export' FROM iam_role_permission WHERE permission_code='development.review';

ALTER TABLE selection_candidate ADD COLUMN development_project_id VARCHAR(36) NULL;
