-- Execute only after an independently verified database backup and ERP-117 activation.
-- This deliberately excludes the new development_* model and every candidate/product/stock table.
START TRANSACTION;
DELETE FROM launch_attachment WHERE kind = 'DEVELOPMENT';
DELETE FROM launch_revision WHERE kind = 'DEVELOPMENT';
DELETE FROM launch_workspace WHERE kind = 'DEVELOPMENT';
DELETE FROM audit_event WHERE category = 'BUSINESS' AND resource_type = 'PRODUCT_DEVELOPMENT';
DELETE FROM product_development;
COMMIT;
