-- One current version per normalized US request, independent refresh clocks.
ALTER TABLE oalur_run ADD COLUMN refresh_mode VARCHAR(10) NOT NULL DEFAULT 'SMART';
CREATE TABLE oalur_policy (kind VARCHAR(24) PRIMARY KEY, hours INT NOT NULL);
INSERT INTO oalur_policy(kind,hours) VALUES
 ('MARKET',24),('PROFILE',72),('SIZE',720),('FEES',168),('DAILY',24),('MONTHLY',720),
 ('REVERSE',72),('SEARCH',24),('WEEK',168),('MONTH',720),('EXACT_WEEK',168),('EXACT_MONTH',720),
 ('REVIEWS',168),('CATEGORY',720),('EMPTY',72),('FREQUENCY',72),('DISTRIBUTION',72),('ARCHIVE',720);
CREATE TABLE oalur_pool (
 cache_id VARCHAR(64) PRIMARY KEY, kind VARCHAR(24) NOT NULL, subject VARCHAR(180) NOT NULL,
 asin VARCHAR(10), payload MEDIUMTEXT, received BIGINT NOT NULL, empty_at BIGINT, note VARCHAR(220),
 image_url VARCHAR(1024), query_json TEXT
);
CREATE INDEX ix_op_ref ON oalur_pool(asin,kind);
CREATE INDEX ix_op_day ON oalur_pool(received);
CREATE TABLE oalur_history (
 asin VARCHAR(10) NOT NULL, day_key VARCHAR(10) NOT NULL, kind VARCHAR(24) NOT NULL,
 received BIGINT NOT NULL, payload MEDIUMTEXT NOT NULL, PRIMARY KEY(asin,kind,day_key)
);
CREATE TABLE oalur_review (
 asin VARCHAR(10) NOT NULL, is_parent BOOLEAN NOT NULL, review_key VARCHAR(64) NOT NULL,
 received BIGINT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(asin,is_parent,review_key)
);
CREATE TABLE oalur_usage (
 day_key VARCHAR(10) NOT NULL, module_name VARCHAR(24) NOT NULL, kind VARCHAR(24) NOT NULL,
 outcome VARCHAR(12) NOT NULL, hits BIGINT NOT NULL, PRIMARY KEY(day_key,module_name,kind,outcome)
);
CREATE TABLE oalur_workspace (
 owner_id VARCHAR(80) NOT NULL, item_type VARCHAR(24) NOT NULL, item_key VARCHAR(150) NOT NULL,
 payload MEDIUMTEXT NOT NULL, changed_at VARCHAR(40) NOT NULL, PRIMARY KEY(owner_id,item_type,item_key)
);
