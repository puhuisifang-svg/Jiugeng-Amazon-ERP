-- Keep the original application binding intact. It is never a bearer token.
ALTER TABLE oalur_api ADD COLUMN access_sealed TEXT;
ALTER TABLE oalur_api ADD COLUMN access_kind VARCHAR(16);
UPDATE oalur_api SET connection='TOKEN_REQUIRED' WHERE sealed IS NOT NULL AND access_sealed IS NULL;
-- A process-local v1 token cannot be recovered. Leave in-flight items resumable, never auto-run them.
UPDATE oalur_run SET state='PAUSED',owner_token=NULL,lease_until=0,detail='旧版令牌未保存，请先提供已有令牌'
WHERE channel='API' AND state IN ('RUNNING','QUEUED')
  AND EXISTS (SELECT 1 FROM oalur_api WHERE id=1 AND connection='TOKEN_REQUIRED');
