CREATE INDEX idx_watch_detected_store ON watch_new_product_event(first_detected_at,store_id);
CREATE INDEX idx_collection_schedule_latest ON collection_job(schedule_id,created_at,id);
CREATE INDEX idx_monitor_changed_latest ON monitor_snapshot(target_id,decision,observed_at,id);
CREATE INDEX idx_monitor_list_page ON monitor_target(removed,created_at DESC,id ASC);
