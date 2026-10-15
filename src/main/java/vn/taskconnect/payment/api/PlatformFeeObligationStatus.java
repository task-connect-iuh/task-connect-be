package vn.taskconnect.payment.api;

/**
 * Trang thai nghia vu Tasker tu nop phi nen tang cho 1 booking tra tien mat (PaymentMethod.
 * FEE_ONLY_ESCROW, quyet dinh nguoi dung 2026-10-15) - xem payment.entity.PlatformFeeObligation.
 */
public enum PlatformFeeObligationStatus {
    /** Vua tao (luc Poster "Xac nhan hoan tat"), con trong han, chua thanh toan. */
    PENDING,
    /** Da qua han ma van chua thanh toan - chan Tasker ung tuyen viec moi (TaskApplicationService.apply()). */
    OVERDUE,
    /** Da thanh toan xong qua PayOS - het cho du truoc do PENDING hay OVERDUE. */
    PAID
}
