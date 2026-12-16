-- Optional presentation only. The searchable remark and existing snapshots stay intact.
ALTER TABLE dashboard_today_shipment ADD COLUMN remark_format VARCHAR(500) NULL;
ALTER TABLE dashboard_pending_shipment ADD COLUMN remark_format VARCHAR(500) NULL;
