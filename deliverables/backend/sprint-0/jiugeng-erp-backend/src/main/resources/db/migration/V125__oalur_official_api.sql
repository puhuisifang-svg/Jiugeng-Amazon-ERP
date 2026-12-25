-- The web binding and historical runs remain inert. Never interpret a browser session as an API key.
CREATE TABLE oalur_api (
  id INT PRIMARY KEY, sealed TEXT, app_hint VARCHAR(40), verified_at VARCHAR(40),
  connection VARCHAR(25) NOT NULL DEFAULT 'UNBOUND', completed_at VARCHAR(40), plan_day VARCHAR(10),
  monthly BOOLEAN NOT NULL DEFAULT FALSE, keywords BOOLEAN NOT NULL DEFAULT FALSE,
  daily_point BOOLEAN NOT NULL DEFAULT FALSE,
  invokes BIGINT, remaining BIGINT, quota_at VARCHAR(40)
);
INSERT INTO oalur_api(id) VALUES(1);
ALTER TABLE oalur_run ADD COLUMN channel VARCHAR(10) NOT NULL DEFAULT 'WEB';
ALTER TABLE oalur_task ADD COLUMN note VARCHAR(200);
