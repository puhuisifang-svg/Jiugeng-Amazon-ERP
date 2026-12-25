-- A reversible selection decision, independent of rejection or approval.
ALTER TABLE selection_followup ADD COLUMN parked BOOLEAN NOT NULL DEFAULT FALSE;
