-- Them loai giao dich ESCROW_REFUND (hoan tien HELD -> REFUNDED, cong lai vao vi Poster, amount
-- DUONG - khac ESCROW_HOLD/ESCROW_TOPUP la tien RA khoi vi Poster luc giu, amount AM). Xem
-- WalletTransactionType, PaymentFacadeImpl.refund().
ALTER TABLE `payment_wallet_transactions`
  DROP CONSTRAINT `ck_payment_wallet_tx_type`;
ALTER TABLE `payment_wallet_transactions`
  ADD CONSTRAINT `ck_payment_wallet_tx_type`
    CHECK (`type` IN ('DEPOSIT_SIMULATED', 'ESCROW_HOLD', 'ESCROW_TOPUP', 'ESCROW_RELEASE', 'ESCROW_REFUND'));
