-- Bestsellers lists (manual curation) + outbound store purchase links.
-- Additive only. Does not alter existing book IDs or user relations.

CREATE TABLE IF NOT EXISTS bestseller_lists (
    id              BIGSERIAL PRIMARY KEY,
    list_type       VARCHAR(16) NOT NULL,
    title           VARCHAR(200) NOT NULL,
    source_name     VARCHAR(120) NOT NULL,
    source_url      VARCHAR(500),
    period_start    DATE NOT NULL,
    period_end      DATE NOT NULL,
    status          VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    created_by      VARCHAR(64),
    updated_by      VARCHAR(64),
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    CONSTRAINT chk_bestseller_list_type CHECK (list_type IN ('WEEKLY', 'MONTHLY')),
    CONSTRAINT chk_bestseller_list_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT chk_bestseller_period CHECK (period_end >= period_start)
);

CREATE INDEX IF NOT EXISTS idx_bestseller_lists_type_status
    ON bestseller_lists (list_type, status);

CREATE TABLE IF NOT EXISTS bestseller_list_items (
    id              BIGSERIAL PRIMARY KEY,
    list_id         BIGINT NOT NULL REFERENCES bestseller_lists(id) ON DELETE CASCADE,
    book_id         BIGINT NOT NULL,
    rank_position   INT NOT NULL,
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    CONSTRAINT uq_bestseller_list_rank UNIQUE (list_id, rank_position),
    CONSTRAINT uq_bestseller_list_book UNIQUE (list_id, book_id),
    CONSTRAINT chk_bestseller_rank_positive CHECK (rank_position >= 1)
);

CREATE INDEX IF NOT EXISTS idx_bestseller_list_items_book_id
    ON bestseller_list_items (book_id);

CREATE TABLE IF NOT EXISTS book_store_links (
    id              BIGSERIAL PRIMARY KEY,
    book_id         BIGINT NOT NULL,
    store_code      VARCHAR(32) NOT NULL,
    product_url     VARCHAR(1000) NOT NULL,
    isbn            VARCHAR(32),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_by      VARCHAR(64),
    updated_by      VARCHAR(64),
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    CONSTRAINT uq_book_store_link UNIQUE (book_id, store_code),
    CONSTRAINT chk_store_code CHECK (store_code IN ('AMAZON_TR', 'KITAPYURDU'))
);

CREATE INDEX IF NOT EXISTS idx_book_store_links_book_id
    ON book_store_links (book_id);
