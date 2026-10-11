package vn.taskconnect.payment.entity;

/**
 * Trang thai 1 phien thanh toan chi phi phat sinh qua PayOS cho 1 escrow hold
 * (payment_escrow_topups) - chi tiet trien khai noi bo cua PaymentEscrowTopup, khong public.
 * Chua co code path nao set toi cac trang thai nay dot nay - xem V68, docs/PROGRESS-PAYMENT-MODULE.md.
 */
enum EscrowTopupStatus {
    PENDING,
    PAID,
    FAILED
}
