-- One observation per US keyword, source and reporting period. Empty exact lookups have no payload.
CREATE TABLE oalur_word (
 word_id VARCHAR(64) PRIMARY KEY,
 kind VARCHAR(24) NOT NULL,
 period_key VARCHAR(10) NOT NULL,
 term VARCHAR(180) NOT NULL,
 observed BIGINT NOT NULL,
 payload TEXT
);
