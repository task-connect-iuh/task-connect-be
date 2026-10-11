-- Fix-forward da du bao tu V50: mo rong CHECK status them RELEASED (quyet dinh nguoi dung
-- 2026-10-07) - PaymentFacade.release() goi tu BookingFacadeImpl.confirmCompletion() (Poster
-- bam "Xac nhan hoan tat"), cong tien gia lap vao vi Tasker. VAN KHONG them REFUNDED (huy mot
-- booking da CONFIRMED van ngoai pham vi, xem Javadoc BookingStatus).
ALTER TABLE `payment_escrow_holds`
  DROP CONSTRAINT `ck_payment_escrow_holds_status`;
ALTER TABLE `payment_escrow_holds`
  ADD CONSTRAINT `ck_payment_escrow_holds_status` CHECK (`status` IN ('HELD', 'RELEASED'));

-- Them loai giao dich ESCROW_RELEASE (cong tien vao vi Tasker luc giai ngan, amount DUONG -
-- khac ESCROW_HOLD/ESCROW_TOPUP la tien RA khoi vi Poster, amount AM) - xem WalletTransactionType.
ALTER TABLE `payment_wallet_transactions`
  DROP CONSTRAINT `ck_payment_wallet_tx_type`;
ALTER TABLE `payment_wallet_transactions`
  ADD CONSTRAINT `ck_payment_wallet_tx_type`
    CHECK (`type` IN ('DEPOSIT_SIMULATED', 'ESCROW_HOLD', 'ESCROW_TOPUP', 'ESCROW_RELEASE'));
