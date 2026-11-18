package vn.taskconnect.complaint.api;

/** Ket luan Admin tuyen khi phan xu 1 khieu nai dang ARBITRATION (giveVerdict()). */
public enum VerdictType {
    REFUND_POSTER,
    REJECT_COMPLAINT,
    /** Yeu cau Tasker lam lai, khong hoan tien - chi cho phep neu complaint chua tung duoc mo lai 1 lan nao (xem Complaint.isReopened()). */
    REQUIRE_REDO
}
