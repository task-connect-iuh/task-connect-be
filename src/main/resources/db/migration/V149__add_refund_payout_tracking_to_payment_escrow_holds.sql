-- Vá 2 lo hong trong luong hoan tien tu dong khi Poster huy booking (PaymentFacadeImpl.payoutEscrowRefund):
-- 1) EscrowRefundPayoutJob chi goi PayOS 1 lan roi bo qua vinh vien (refund_payos_payout_id IS NULL
--    la dieu kien duy nhat), khong bao gio kiem tra PayOS co thuc su chi tien thanh cong hay khong.
--    Them refund_completed_at/refund_failure_reason de doi chieu dinh ky (giong
--    PaymentWithdrawReconciliationJob doi voi payment_withdraw_requests).
-- 2) refund_idempotency_key da duoc them tu V145/V147 nhung chua bao gio duoc Java ghi/dung - code
--    van goi UUID.randomUUID() moi lan, co the chi tien 2 lan neu goi lai sau khi mat phan hoi PayOS.
--    Khong can migration moi cho cot nay, chi can noi Java vao dung cot da co.
ALTER TABLE `payment_escrow_holds`
  ADD COLUMN `refund_completed_at` DATETIME(3) NULL AFTER `refund_idempotency_key`,
  ADD COLUMN `refund_failure_reason` VARCHAR(255) NULL AFTER `refund_completed_at`;
