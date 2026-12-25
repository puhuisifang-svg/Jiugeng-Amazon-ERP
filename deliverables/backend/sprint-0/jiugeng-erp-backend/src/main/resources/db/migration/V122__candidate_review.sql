-- Additive. No candidate identity, ASIN, project or approval is rewritten.
CREATE TABLE selection_followup (
    candidate_id VARCHAR(64) PRIMARY KEY,
    due_date DATE NULL,
    focus VARCHAR(400) NOT NULL,
    baseline MEDIUMTEXT NOT NULL,
    version BIGINT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_selection_followup_due ON selection_followup(due_date, candidate_id);
CREATE TABLE selection_review_log (
    id VARCHAR(36) PRIMARY KEY,
    candidate_id VARCHAR(64) NOT NULL,
    operation VARCHAR(24) NOT NULL,
    note VARCHAR(2000) NOT NULL,
    actor_id VARCHAR(64) NOT NULL,
    actor_name VARCHAR(200) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_selection_review_log ON selection_review_log(candidate_id, created_at);
CREATE TABLE selection_project_reference (
    candidate_id VARCHAR(64) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    PRIMARY KEY(candidate_id,project_id)
);
CREATE INDEX idx_selection_reference_project ON selection_project_reference(project_id);
CREATE TABLE selection_approval_snapshot (
    candidate_id VARCHAR(64) PRIMARY KEY,
    snapshot MEDIUMTEXT NOT NULL
);
