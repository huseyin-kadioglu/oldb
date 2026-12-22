-- The "dropped" (Bırakılanlar) reading status was removed from the product.
-- A dropped book was never read or owned, so it simply returns to "no status".
DELETE FROM user_book_map WHERE status = 'DROPPED';
DELETE FROM user_activity WHERE status = 'DROPPED';
DELETE FROM user_library WHERE status = 'DROPPED';
