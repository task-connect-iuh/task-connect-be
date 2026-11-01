-- Tach tag nhanh (RATE_TAGS o FE, vd "Dung gio") ra khoi comment tu do - truoc migration nay
-- tag duoc gop thang vao chuoi comment luc gui (xem Javadoc cu cua ReviewFacadeImpl.submit()),
-- khong hien thi duoc rieng dang badge. Luu JSON array trong cot TEXT, cung quy uoc voi
-- matching_task_embedding_cache.vector/matching_tasker_profile_embeddings.vector
-- (V35__create_matching_tables.sql) - khong dung kieu JSON native cua MariaDB.
ALTER TABLE review_reviews
    ADD COLUMN tags TEXT NULL COMMENT 'JSON array cua tag nhanh da chon, vd ["Dung gio","Bao gia ro truoc khi lam"]';
