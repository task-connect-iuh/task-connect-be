-- Theo doi so lan thu xu ly 1 su kien outbox (Checkpoint 13, bao cao nguoi dung 2026-10-15: bo
-- RabbitMQ xong thi retry cua PaymentEscrowEventPollingJob la VO HAN - khac han ban RabbitMQ cu
-- (toi da 6 lan roi roi vao Dead Letter Queue, dung spam/cho nguoi kiem tra thu cong). Khoi phuc
-- dung y nghia do ma khong can broker: attempt_count = so lan DA thu that bai (KHONG tinh lan
-- thanh cong - thanh cong thi published_at duoc ghi, khong con can attempt_count nua), last_error
-- = thong diep loi lan gan nhat (cat gon 500 ky tu), failed_at = moc "da bo cuoc" (dat sau lan
-- thu thu 6 - xem PaymentEscrowEventPollingJob.MAX_ATTEMPTS) - tu day OutboxPublisher.
-- pollUnpublished() KHONG con lay ra dong nay nua (dieu kien WHERE them failed_at IS NULL), dung
-- vai tro tuong duong DLQ cu: dung spam retry, nguoi kiem tra tu truy van truc tiep
-- `SELECT * FROM payment_outbox_messages WHERE failed_at IS NOT NULL`.
ALTER TABLE `payment_outbox_messages`
  ADD COLUMN `attempt_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'so lan da thu xu ly that bai' AFTER `payload`,
  ADD COLUMN `last_error` VARCHAR(500) NULL COMMENT 'thong diep loi lan thu gan nhat, NULL neu chua tung loi' AFTER `attempt_count`,
  ADD COLUMN `failed_at` DATETIME(3) NULL COMMENT 'moc bo cuoc sau khi het nguong thu lai, NULL = van con duoc thu tiep' AFTER `published_at`;
