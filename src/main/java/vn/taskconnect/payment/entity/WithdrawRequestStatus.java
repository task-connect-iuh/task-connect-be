package vn.taskconnect.payment.entity;

/**
 * Trang thai 1 yeu cau rut tien Tasker qua PayOS payout API (payment_withdraw_requests) - chi
 * tiet trien khai noi bo cua PaymentWithdrawRequest, khong public. PENDING luc moi tao (balance
 * da bi tru ngay/giu cho), PROCESSING trong luc goi PayOS, COMPLETED/FAILED la trang thai cuoi.
 * Chua co code path nao set toi cac trang thai nay dot nay - xem V67, docs/PROGRESS-PAYMENT-MODULE.md.
 */
enum WithdrawRequestStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}
