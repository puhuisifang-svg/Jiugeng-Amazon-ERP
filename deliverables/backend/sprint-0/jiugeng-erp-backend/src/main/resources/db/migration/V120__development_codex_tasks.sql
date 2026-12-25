-- A pairing stores a public challenge and a one-way reference to the existing ERP session.
CREATE TABLE iam_codex_pair (
 actor_id VARCHAR(64) PRIMARY KEY,
 device_hash CHAR(64) NOT NULL UNIQUE,
 session_hash CHAR(64) NOT NULL,
 expires_at TIMESTAMP NOT NULL
);
CREATE TABLE development_codex_task (
 id VARCHAR(36) PRIMARY KEY,
 actor_id VARCHAR(64) NOT NULL,
 subject_id VARCHAR(48) NOT NULL,
 style_id VARCHAR(36) NOT NULL,
 kind VARCHAR(16) NOT NULL,
 scope_key CHAR(64) NULL UNIQUE,
 state VARCHAR(16) NOT NULL,
 revision BIGINT NOT NULL,
 source_json MEDIUMTEXT NOT NULL,
 answer_json MEDIUMTEXT NULL,
 selected_json MEDIUMTEXT NULL,
 claimant CHAR(64) NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 claimed_at TIMESTAMP NULL,
 returned_at TIMESTAMP NULL,
 closed_at TIMESTAMP NULL
);
CREATE INDEX idx_codex_actor_queue ON development_codex_task(actor_id,state,created_at);
