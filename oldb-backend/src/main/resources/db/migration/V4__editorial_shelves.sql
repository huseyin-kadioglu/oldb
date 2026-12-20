-- Editorial home shelves. Ordered collections, not ranked bestsellers.
-- Additive only.

CREATE TABLE IF NOT EXISTS editorial_shelves (
    id                  BIGSERIAL PRIMARY KEY,
    title               VARCHAR(200) NOT NULL,
    description         VARCHAR(1000),
    sort_order          INT NOT NULL DEFAULT 0,
    starts_on           DATE,
    ends_on             DATE,
    status              VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    collection_url      VARCHAR(1000),
    created_by          VARCHAR(64),
    updated_by          VARCHAR(64),
    created_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at          TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    CONSTRAINT chk_editorial_shelf_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'INACTIVE')),
    CONSTRAINT chk_editorial_shelf_window CHECK (ends_on IS NULL OR starts_on IS NULL OR ends_on >= starts_on)
);

CREATE INDEX IF NOT EXISTS idx_editorial_shelves_status_sort
    ON editorial_shelves (status, sort_order, id);

CREATE TABLE IF NOT EXISTS editorial_shelf_items (
    id              BIGSERIAL PRIMARY KEY,
    shelf_id        BIGINT NOT NULL REFERENCES editorial_shelves(id) ON DELETE CASCADE,
    book_id         BIGINT NOT NULL,
    position        INT NOT NULL,
    created_at      TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    CONSTRAINT uq_editorial_shelf_book UNIQUE (shelf_id, book_id),
    CONSTRAINT uq_editorial_shelf_position UNIQUE (shelf_id, position),
    CONSTRAINT chk_editorial_shelf_position CHECK (position >= 1)
);

CREATE INDEX IF NOT EXISTS idx_editorial_shelf_items_book_id
    ON editorial_shelf_items (book_id);
