-- Chi phi phat sinh: tu "gia chinh xac" sang "khoang gia + xac nhan gia thuc te" (yeu cau nguoi
-- dung 2026-10-29) - giai quyet mismatch giua gia Tasker de xuat luc dang va gia thuc te luc mua:
-- Tasker dang KHOANG GIA (min/max) cho tung khoan, Poster duyet khoang gia do (CHUA mat tien),
-- Tasker di mua roi xac nhan gia THUC TE + hoa don (actual_amount/receipt_photo_url) - chi khi do
-- batch moi chuyen CONFIRMED va Poster moi thuc su thanh toan. Xem TaskExtraCostBatch.confirmPrice().

ALTER TABLE `task_extra_cost_items`
  ADD COLUMN `min_amount` BIGINT UNSIGNED NULL AFTER `amount`,
  ADD COLUMN `max_amount` BIGINT UNSIGNED NULL AFTER `min_amount`,
  ADD COLUMN `actual_amount` BIGINT UNSIGNED NULL AFTER `max_amount`,
  ADD COLUMN `receipt_photo_url` VARCHAR(500) NULL COMMENT 'anh hoa don/vat pham thuc te, bat buoc khi Tasker xac nhan gia (confirm-price), khac photo_url (tuy chon, chi anh minh hoa luc dang)' AFTER `actual_amount`;

-- Backfill du lieu cu: coi amount cu la ca min va max (khoang gia "diem"), chua co gia thuc te.
UPDATE `task_extra_cost_items` SET `min_amount` = `amount`, `max_amount` = `amount`;

ALTER TABLE `task_extra_cost_items`
  MODIFY COLUMN `min_amount` BIGINT UNSIGNED NOT NULL,
  MODIFY COLUMN `max_amount` BIGINT UNSIGNED NOT NULL;

ALTER TABLE `task_extra_cost_batches`
  MODIFY COLUMN `total_amount` BIGINT UNSIGNED NULL COMMENT 'cache = SUM(items.actual_amount), CHI co gia tri khi status = CONFIRMED - null trong luc PENDING/APPROVED (chi co khoang uoc luong, xem total_min_amount/total_max_amount)',
  ADD COLUMN `total_min_amount` BIGINT UNSIGNED NULL AFTER `total_amount`,
  ADD COLUMN `total_max_amount` BIGINT UNSIGNED NULL AFTER `total_min_amount`,
  ADD COLUMN `confirm_deadline_at` DATETIME(3) NULL COMMENT 'han 6h Tasker phai xac nhan gia thuc te sau khi Poster duyet, qua han ma chua confirm thi tu EXPIRED (lazy, xem TaskExtraCostService.buildSummary)' AFTER `reviewed_at`,
  ADD COLUMN `confirmed_at` DATETIME(3) NULL AFTER `confirm_deadline_at`,
  ADD COLUMN `withdraw_reason_code` VARCHAR(50) NULL COMMENT 'bat buoc khi Tasker tu huy batch dang APPROVED (gia thuc te lech khoang) - optional khi huy luc con PENDING' AFTER `withdrawn_at`,
  ADD COLUMN `withdraw_reason_note` VARCHAR(500) NULL COMMENT 'bat buoc khi withdraw_reason_code = OTHER' AFTER `withdraw_reason_code`;

-- Backfill: batch cu coi nhu khoang gia = gia da duyet, khong migrate nguoc sang CONFIRMED thuc.
UPDATE `task_extra_cost_batches` SET `total_min_amount` = `total_amount`, `total_max_amount` = `total_amount`;

ALTER TABLE `task_extra_cost_batches`
  MODIFY COLUMN `total_min_amount` BIGINT UNSIGNED NOT NULL,
  MODIFY COLUMN `total_max_amount` BIGINT UNSIGNED NOT NULL;

ALTER TABLE `task_extra_cost_batches` DROP CONSTRAINT `ck_task_extra_cost_batches_status`;
ALTER TABLE `task_extra_cost_batches` ADD CONSTRAINT `ck_task_extra_cost_batches_status`
  CHECK (`status` IN ('PENDING', 'APPROVED', 'CONFIRMED', 'REJECTED', 'WITHDRAWN', 'EXPIRED'));
