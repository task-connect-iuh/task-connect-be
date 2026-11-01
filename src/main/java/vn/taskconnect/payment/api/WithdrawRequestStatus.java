package vn.taskconnect.payment.api;

/**
 * Trang thai 1 yeu cau rut tien Tasker qua PayOS payout API (payment_withdraw_requests, xem
 * V67). Public (khac thiet ke ban dau "khong public" cua V67) vi WithdrawRequestSummary - DTO
 * tra ra ngoai module qua PaymentFacade - can khai bao kieu nay. PENDING luc moi tao (balance da
 * bi tru ngay/giu cho - xem PaymentFacadeImpl.requestWithdrawal()), PROCESSING sau khi goi PayOS
 * thanh cong (dang cho PaymentWithdrawReconciliationJob xac nhan), COMPLETED/FAILED la trang
 * thai cuoi.
 */
public enum WithdrawRequestStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}
