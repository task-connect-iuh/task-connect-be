package vn.taskconnect.complaint.api;

/**
 * {@code PENDING_PAYMENT -> PAID -> REFUNDED_TO_POSTER}; qua dueAt ma chua PAID thi
 * {@code -> OVERDUE} (van chap nhan markPaid() sau do, chi la da bi chan nhan viec moi trong luc
 * cho - cung tinh than voi PlatformFeeObligationStatus).
 */
public enum RefundObligationStatus {
    PENDING_PAYMENT,
    PAID,
    REFUNDED_TO_POSTER,
    OVERDUE
}
