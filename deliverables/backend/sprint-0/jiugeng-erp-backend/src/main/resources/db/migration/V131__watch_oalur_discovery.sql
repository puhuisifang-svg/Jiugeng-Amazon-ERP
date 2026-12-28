-- Keep every historical provider snapshot. Only new rows carry a discovery classification.
ALTER TABLE watch_presence ADD COLUMN listing_date DATE NULL;
ALTER TABLE watch_presence ADD COLUMN parent_asin VARCHAR(16) NULL;
ALTER TABLE watch_presence ADD COLUMN discovery VARCHAR(16) NULL;
ALTER TABLE watch_presence ADD COLUMN sales_30 BIGINT NULL;
CREATE INDEX idx_watch_presence_product ON watch_presence(store_id,asin,first_at);
CREATE INDEX idx_watch_event_product ON watch_new_product_event(store_id,asin);
CREATE TABLE watch_choice (
    user_id VARCHAR(36) NOT NULL,
    store_id VARCHAR(36) NOT NULL,
    asin VARCHAR(16) NOT NULL,
    choice VARCHAR(12) NOT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(user_id,store_id,asin),
    CONSTRAINT ck_watch_choice CHECK(choice IN ('UNREAD','SEEN','SAVED'))
);
-- Fence old in-flight results without touching other modules or their provider budgets.
UPDATE collection_job SET status='CANCELLED',lease_token=NULL,lease_until=NULL,reason='上新监控已切换为鸥鹭巡店'
WHERE status IN ('QUEUED','RUNNING','RETRY') AND schedule_id IN
 (SELECT id FROM collection_schedule WHERE kind IN ('STORE','WATCH_NOVELTY'));
UPDATE collection_schedule SET enabled=FALSE,manual_requested=FALSE,version=version+1 WHERE kind='WATCH_NOVELTY';
UPDATE collection_schedule SET provider='oalur-us',version=version+1,manual_requested=FALSE WHERE kind='STORE';
-- Keep custom wall clocks, intervals and pause state. Change only the original untouched default.
UPDATE collection_schedule SET local_time='08:00',time_zone='Asia/Shanghai'
WHERE kind='STORE' AND timing_version=0 AND local_time='03:00' AND time_zone='America/Los_Angeles';
