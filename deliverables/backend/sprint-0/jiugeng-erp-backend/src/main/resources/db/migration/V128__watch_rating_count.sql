-- A reported zero is distinct from a missing star rating.
ALTER TABLE watch_presence ADD COLUMN rating_count INTEGER NULL;
