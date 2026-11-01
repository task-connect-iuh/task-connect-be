-- Dong OPEN-QUESTIONS.md "Het han thanh toan chi phi phat sinh" (quyet dinh nguoi dung 2026-10-14):
-- phien "Nap" het han admin.system_parameters.escrow_payment_timeout_minutes ma chua thanh toan
-- (cung nguong voi lan giu tien dau tien) thi coi nhu Poster khong dong y chi phi phat sinh do
-- nua - batch chuyen EXPIRED (xem TaskExtraCostBatch.expire(), PaymentEscrowTopupExpiryJob).
ALTER TABLE `payment_escrow_topups`
  ADD COLUMN `expires_at` DATETIME(3) NULL COMMENT 'han thanh toan, NULL cho du lieu cu truoc dot nay' AFTER `paid_at`;

-- Tach DROP/ADD thanh 2 cau ALTER TABLE rieng - MariaDB am tham bo qua phan ADD neu gop chung
-- 1 cau bang dau phay khi trung ten constraint (xem V15__fix_cancelled_status_check_constraints.sql).
ALTER TABLE `task_extra_cost_batches`
  DROP CONSTRAINT `ck_task_extra_cost_batches_status`;
ALTER TABLE `task_extra_cost_batches`
  ADD CONSTRAINT `ck_task_extra_cost_batches_status`
    CHECK (`status` IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'EXPIRED'));
