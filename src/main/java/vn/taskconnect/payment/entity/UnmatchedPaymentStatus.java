package vn.taskconnect.payment.entity;

/**
 * Trang thai xu ly cua mot khoan tien chua dinh danh. Chi hai gia tri: dong nay hoac con cho Admin
 * doi soat, hoac da duoc xu ly xong. Khong co trang thai "bo qua" - mot khoan tien that khong bao
 * gio duoc dong lai ma khong co ghi chu xu ly (xem resolution_note trong V146).
 */
public enum UnmatchedPaymentStatus {

    /** Moi ghi nhan, chua ai doi soat. */
    PENDING_REVIEW,

    /** Admin da doi soat va xu ly xong (hoan tay, hoac xac nhan la webhook test khong co tien that). */
    RESOLVED
}
