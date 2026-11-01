-- Them 3 loai giao dich rut tien Tasker (WalletTransactionType moi) va cot tham chieu toi
-- payment_withdraw_requests - xem docs/PROGRESS-PAYMENT-MODULE.md Checkpoint 7.
-- WITHDRAW_HOLD: giu cho ngay luc tao yeu cau rut (amount AM, tru balance ngay).
-- WITHDRAW_SETTLED: PayOS xac nhan payout hoan tat (amount 0 - balance DA tru tu WITHDRAW_HOLD,
--   dong nay chi la dau danh dau ket thuc trong so giao dich, khong doi balance them).
-- WITHDRAW_REVERSED: payout that bai, hoan lai balance (amount DUONG, cong lai dung so da giu).
ALTER TABLE `payment_wallet_transactions`
  DROP CONSTRAINT `ck_payment_wallet_tx_type`;
ALTER TABLE `payment_wallet_transactions`
  ADD CONSTRAINT `ck_payment_wallet_tx_type`
    CHECK (`type` IN ('DEPOSIT_SIMULATED', 'ESCROW_HOLD', 'ESCROW_TOPUP', 'ESCROW_RELEASE',
      'ESCROW_REFUND', 'WITHDRAW_HOLD', 'WITHDRAW_SETTLED', 'WITHDRAW_REVERSED'));

ALTER TABLE `payment_wallet_transactions`
  ADD COLUMN `reference_withdraw_request_id` BINARY(16) NULL
    COMMENT 'yeu cau rut tien lien quan, null neu giao dich khong gan yeu cau rut nao' AFTER `reference_booking_id`;

ALTER TABLE `payment_wallet_transactions`
  ADD CONSTRAINT `fk_payment_wallet_tx_withdraw_request`
    FOREIGN KEY (`reference_withdraw_request_id`) REFERENCES `payment_withdraw_requests` (`id`);
