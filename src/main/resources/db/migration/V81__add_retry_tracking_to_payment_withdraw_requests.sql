-- Theo doi retry tu dong cho payout PayOS loi (Checkpoint 9, quyet dinh nguoi dung ve lich retry
-- cu the: 6 lan thu - ngay lap tuc, +1p, +5p, +15p, +30p, +60p - xem PayoutRetryPolicy,
-- PaymentPayoutRetryJob). retry_count = so lan DA thu (ke ca lan dau), next_retry_at = moc thoi
-- gian PaymentPayoutRetryJob se nhat len de thu lai, NULL neu chua co lich (chua tung that bai,
-- hoac da het nguong/da xong).
ALTER TABLE `payment_withdraw_requests`
  ADD COLUMN `retry_count` INT NOT NULL DEFAULT 0 COMMENT 'so lan da thu goi PayOS, ke ca lan dau' AFTER `payos_payout_id`,
  ADD COLUMN `next_retry_at` DATETIME(3) NULL COMMENT 'moc gio thu lai tiep theo, NULL neu khong co lich' AFTER `retry_count`;
