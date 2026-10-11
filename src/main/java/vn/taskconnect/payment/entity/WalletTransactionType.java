package vn.taskconnect.payment.entity;

/**
 * Loai 1 dong payment_wallet_transactions - chi tiet trien khai noi bo cua PaymentWalletTransaction
 * (khong public, khong lo ra ngoai module Payment qua api/). DEPOSIT_SIMULATED la tien gia lap
 * "nap vao" vi (tang balance); ESCROW_HOLD/ESCROW_TOPUP la tien "chuyen di" sang tam giu (giam
 * balance) - tach rieng 2 loai nay chi de doc lai so giao dich de phan biet duoc lan giu dau
 * (holdInitial) voi lan nap them sau do (topUpToTarget), xem PaymentFacadeImpl. ESCROW_RELEASE
 * (2026-10-07) la tien "cong vao" vi Tasker luc giai ngan (tang balance, nguoc huong voi
 * ESCROW_HOLD/ESCROW_TOPUP vi la vi KHAC - vi Tasker, khong phai vi Poster). ESCROW_REFUND (moi,
 * tich hop PayOS) la tien "cong lai" vi Poster luc huy booking con CONFIRMED (tang balance, cung
 * huong voi ESCROW_RELEASE nhung vi Poster) - xem PaymentFacadeImpl.refund(),
 * V65__add_escrow_refund_type_to_payment_wallet_transactions.sql.
 */
enum WalletTransactionType {
    DEPOSIT_SIMULATED,
    ESCROW_HOLD,
    ESCROW_TOPUP,
    ESCROW_RELEASE,
    ESCROW_REFUND
}
