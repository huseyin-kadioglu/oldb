-- Radar rafı gerçek ekleme tarihine ihtiyaç duyar.
-- updated_at her değişiklikte yenilendiği için oluşturma tarihi yerine kullanılamaz.
-- Mevcut satırlar geriye dönük doldurulmaz; created_at boş satırlar radar sayımına girmez.
ALTER TABLE public.user_book_map
    ADD COLUMN IF NOT EXISTS created_at timestamp(6) without time zone;

CREATE INDEX IF NOT EXISTS idx_user_book_map_status_created
    ON public.user_book_map (status, created_at);
