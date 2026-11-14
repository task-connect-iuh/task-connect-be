-- Cot moi theo doi payout hoan tien khi Poster huy 1 booking CONFIRMED (xem EscrowRefundPayoutJob).
-- Khong them trang thai moi vao EscrowHoldStatus (phai giu dung 5 gia tri goc) - dung cot nullable
-- nay de biet hold REFUNDED nao da duoc PayOS chi tien ve lai cho Poster, mirror
-- complaint_refund_obligations.payos_payout_id.
ALTER TABLE `payment_escrow_holds`
  ADD COLUMN `refund_payos_payout_id` VARCHAR(100) NULL AFTER `expires_at`;
