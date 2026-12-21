ALTER TABLE user_login_days
    ADD COLUMN IF NOT EXISTS open_count integer NOT NULL DEFAULT 1;
