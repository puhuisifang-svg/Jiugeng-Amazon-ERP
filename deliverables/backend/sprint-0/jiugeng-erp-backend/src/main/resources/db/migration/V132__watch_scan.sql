-- A reader handles an ASIN once, regardless of how many shops carry it.
CREATE TABLE watch_scan_state (
  actor_id VARCHAR(64) NOT NULL,
  asin VARCHAR(16) NOT NULL,
  choice VARCHAR(12) NOT NULL,
  version BIGINT NOT NULL,
  PRIMARY KEY(actor_id,asin),
  CONSTRAINT ck_scan_choice CHECK(choice IN ('UNREAD','SEEN','MONITOR','CANDIDATE','BOTH','ARCHIVE'))
);
INSERT INTO watch_scan_state(actor_id,asin,choice,version)
 SELECT user_id,asin,CASE WHEN MAX(CASE WHEN choice='SEEN' THEN 1 ELSE 0 END)=1 THEN 'SEEN' ELSE 'UNREAD' END,1
 FROM watch_choice GROUP BY user_id,asin;
CREATE TABLE watch_scan_task (
  id VARCHAR(36) PRIMARY KEY,
  actor_id VARCHAR(64) NOT NULL,
  family VARCHAR(16) NOT NULL,
  active_family VARCHAR(16) NULL,
  state VARCHAR(12) NOT NULL,
  source_json MEDIUMTEXT NOT NULL,
  answer_json TEXT NULL,
  claimant CHAR(64) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uq_scan_task UNIQUE(actor_id,active_family),
  CONSTRAINT ck_scan_task CHECK(state IN ('QUEUED','CLAIMED','RETURNED','CANCELLED'))
);
CREATE INDEX idx_scan_task_history ON watch_scan_task(actor_id,created_at);
CREATE INDEX idx_scan_family ON watch_presence(asin,parent_asin);
