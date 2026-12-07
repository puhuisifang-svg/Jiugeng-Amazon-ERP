-- Customer orders are confirmed on creation. Preserve all content and audit history.
ALTER TABLE customer_order ALTER COLUMN status SET DEFAULT 'CONFIRMED';

UPDATE customer_order
SET status = 'CONFIRMED', version = version + 1, updated_at = CURRENT_TIMESTAMP
WHERE status = 'DRAFT' AND deleted = FALSE;
