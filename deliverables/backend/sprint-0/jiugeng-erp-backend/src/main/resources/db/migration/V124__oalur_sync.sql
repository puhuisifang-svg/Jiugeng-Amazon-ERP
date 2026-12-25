-- Separate channel. No writes to collection_schedule / launch_observation / monitor_target.
CREATE TABLE oalur_config (
  id INT PRIMARY KEY,
  credentials TEXT, account_hint VARCHAR(32), verified_at VARCHAR(40),
  automatic BOOLEAN NOT NULL DEFAULT TRUE, sync_hour INT NOT NULL DEFAULT 8,
  monitor_scope BOOLEAN NOT NULL DEFAULT TRUE, candidate_scope BOOLEAN NOT NULL DEFAULT TRUE,
  last_day VARCHAR(10), last_complete VARCHAR(40), connection VARCHAR(25) NOT NULL DEFAULT 'UNBOUND',
  revision BIGINT NOT NULL DEFAULT 0
);
INSERT INTO oalur_config (id) VALUES (1);
CREATE TABLE oalur_run (
  id VARCHAR(36) PRIMARY KEY, started_at VARCHAR(40) NOT NULL, finished_at VARCHAR(40),
  trigger_kind VARCHAR(12) NOT NULL, state VARCHAR(20) NOT NULL,
  detail VARCHAR(160) NOT NULL, owner_token VARCHAR(36), lease_until BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX ix_oalur_runs ON oalur_run(state,started_at);
CREATE TABLE oalur_task (
  run_id VARCHAR(36) NOT NULL, asin VARCHAR(10) NOT NULL, scope_mask INT NOT NULL,
  state VARCHAR(16) NOT NULL DEFAULT 'PENDING', updated_at VARCHAR(40),
  PRIMARY KEY(run_id,asin), FOREIGN KEY (run_id) REFERENCES oalur_run(id)
);
CREATE INDEX ix_oalur_task ON oalur_task(run_id,state,asin);
CREATE TABLE oalur_snapshot (
  asin VARCHAR(10) NOT NULL, observed_at VARCHAR(40) NOT NULL, run_id VARCHAR(36) NOT NULL,
  payload MEDIUMTEXT NOT NULL, PRIMARY KEY(asin,run_id), FOREIGN KEY (run_id) REFERENCES oalur_run(id)
);
CREATE INDEX ix_oalur_recent ON oalur_snapshot(asin,observed_at);
