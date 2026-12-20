-- Catalog quality foundation: provenance, dual language, external IDs, merge queue, import runs.
-- Backward compatible: additive only. ISBN remains optional.

ALTER TABLE books ADD COLUMN IF NOT EXISTS original_language VARCHAR(16);
ALTER TABLE books ADD COLUMN IF NOT EXISTS source VARCHAR(32);
ALTER TABLE books ADD COLUMN IF NOT EXISTS source_ref VARCHAR(128);
ALTER TABLE books ADD COLUMN IF NOT EXISTS manually_edited_fields TEXT;

ALTER TABLE authors ADD COLUMN IF NOT EXISTS source VARCHAR(32);
ALTER TABLE authors ADD COLUMN IF NOT EXISTS source_ref VARCHAR(128);
ALTER TABLE authors ADD COLUMN IF NOT EXISTS manually_edited_fields TEXT;

-- Existing language values were often OL work/original language — preserve as original_language.
UPDATE books
SET original_language = language
WHERE original_language IS NULL AND language IS NOT NULL AND btrim(language) <> '';

CREATE TABLE IF NOT EXISTS book_identifiers (
    id              BIGSERIAL PRIMARY KEY,
    book_id         BIGINT NOT NULL,
    id_type         VARCHAR(32) NOT NULL,
    id_value        VARCHAR(64) NOT NULL,
    preferred       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    CONSTRAINT uq_book_identifiers_type_value UNIQUE (id_type, id_value)
);

CREATE INDEX IF NOT EXISTS idx_book_identifiers_book_id ON book_identifiers (book_id);

CREATE TABLE IF NOT EXISTS catalog_merge_proposals (
    id              BIGSERIAL PRIMARY KEY,
    source_book_id  BIGINT NOT NULL,
    target_book_id  BIGINT NOT NULL,
    reason          VARCHAR(64) NOT NULL,
    confidence      VARCHAR(16) NOT NULL,
    evidence        TEXT,
    status          VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    resolved_at     TIMESTAMP WITHOUT TIME ZONE,
    resolved_by     VARCHAR(64)
);

CREATE INDEX IF NOT EXISTS idx_catalog_merge_proposals_status ON catalog_merge_proposals (status);

CREATE TABLE IF NOT EXISTS catalog_import_runs (
    id              BIGSERIAL PRIMARY KEY,
    mode            VARCHAR(16) NOT NULL,
    status          VARCHAR(32) NOT NULL,
    source          VARCHAR(32) NOT NULL,
    created_new     INT NOT NULL DEFAULT 0,
    matched         INT NOT NULL DEFAULT 0,
    would_update    INT NOT NULL DEFAULT 0,
    ambiguous       INT NOT NULL DEFAULT 0,
    invalid_count   INT NOT NULL DEFAULT 0,
    report_json     TEXT,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);
