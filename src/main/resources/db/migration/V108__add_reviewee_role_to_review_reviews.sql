-- Tach diem uy tin theo vai tro (quyet dinh nguoi dung 2026-11-09, OQ-06): Tasker duoc cham ve tay nghe/dung gio,
-- Poster duoc cham ve mo ta viec/thanh toan - 2 tieu chi khac nhau nen khong gop chung 1 diem, va UC09 chi can
-- diem Tasker. reviewee_role la VAI TRO cua nguoi DUOC danh gia trong chinh cong viec nay (TASKER = nguoi nhan viec,
-- POSTER = nguoi dang viec), ghi luc gui danh gia (ReviewFacadeImpl.submit()). Day la vai trong giao dich, KHONG
-- phai danh sach role cua tai khoan (1 tai khoan co the la ca Poster lan Tasker o cac cong viec khac nhau).
--
-- Thu tu: them cot NULL -> backfill tu booking_bookings (nguoi duoc danh gia trung tasker_id cua booking thi la
-- TASKER, nguoc lai POSTER) -> ep NOT NULL. Neu con dong nao khong doi chieu duoc booking thi buoc NOT NULL bao loi
-- ro rang thay vi doan vai tro (danh gia chi gui duoc khi booking da COMPLETED nen khong ky vong xay ra).
ALTER TABLE `review_reviews`
  ADD COLUMN `reviewee_role` VARCHAR(10) NULL
    COMMENT 'Vai tro cua nguoi duoc danh gia trong cong viec nay: POSTER hoac TASKER' AFTER `reviewee_id`;

UPDATE `review_reviews` r
  JOIN `booking_bookings` b ON b.`application_id` = r.`application_id`
  SET r.`reviewee_role` = IF(r.`reviewee_id` = b.`tasker_id`, 'TASKER', 'POSTER');

ALTER TABLE `review_reviews`
  MODIFY COLUMN `reviewee_role` VARCHAR(10) NOT NULL
    COMMENT 'Vai tro cua nguoi duoc danh gia trong cong viec nay: POSTER hoac TASKER',
  ADD CONSTRAINT `ck_review_reviews_reviewee_role` CHECK (`reviewee_role` IN ('POSTER', 'TASKER')),
  -- Phuc vu tinh diem uy tin: loc theo nguoi duoc danh gia + vai tro + trang thai cong khai.
  ADD KEY `idx_review_reviews_reputation` (`reviewee_id`, `reviewee_role`, `visibility_status`);
