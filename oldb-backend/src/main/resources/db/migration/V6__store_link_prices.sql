-- Cached customer-visible prices for verified store product links.
-- Additive only. Null means the last fetch did not yield a reliable price.

ALTER TABLE book_store_links
    ADD COLUMN IF NOT EXISTS price_amount NUMERIC(10, 2),
    ADD COLUMN IF NOT EXISTS price_currency VARCHAR(8),
    ADD COLUMN IF NOT EXISTS price_fetched_at TIMESTAMP WITHOUT TIME ZONE;
