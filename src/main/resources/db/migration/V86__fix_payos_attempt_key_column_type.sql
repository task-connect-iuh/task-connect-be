-- V85 tao payos_attempt_key dang CHAR(36), nhung entity PaymentWithdrawRequest.payosAttemptKey
-- chi khai bao @Column(length = 36) (khong columnDefinition rieng) - Hibernate mac dinh anh xa
-- String + length sang VARCHAR, khong phai CHAR, nen Schema-validation luc khoi dong bao loi lech
-- kieu cot. Sua lai VARCHAR(36) cho khop, cung kieu voi idempotency_key/payos_payout_id (cac cot
-- String khac trong cung bang).
ALTER TABLE `payment_withdraw_requests`
  MODIFY COLUMN `payos_attempt_key` VARCHAR(36) NOT NULL COMMENT 'UUID dung lam x-idempotency-key gui PayOS, doi moi khi mo 1 chu ky retry thu cong';
