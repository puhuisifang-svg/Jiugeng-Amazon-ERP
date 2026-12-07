-- External run identities survive worker retries/restarts. Never store API credentials or raw results here.
CREATE TABLE collection_external_run (
    job_id VARCHAR(36) PRIMARY KEY,
    actor VARCHAR(120) NOT NULL,
    run_id VARCHAR(100),
    reserved_usd DECIMAL(10,4) NOT NULL,
    state VARCHAR(30) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
CREATE INDEX idx_collection_external_budget ON collection_external_run(created_at);
