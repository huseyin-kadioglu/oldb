-- Where a published editorial collection appears. Existing rows default to both surfaces.
-- Additive only.

ALTER TABLE editorial_shelves
    ADD COLUMN IF NOT EXISTS placement VARCHAR(16) NOT NULL DEFAULT 'BOTH';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_editorial_shelf_placement'
    ) THEN
        ALTER TABLE editorial_shelves
            ADD CONSTRAINT chk_editorial_shelf_placement
            CHECK (placement IN ('HOME', 'DISCOVER', 'BOTH'));
    END IF;
END $$;
