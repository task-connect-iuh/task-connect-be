package vn.taskconnect.complaint.api;

/**
 * Vong doi 1 khieu nai: {@code NEGOTIATING -> (AGREED | WITHDRAWN | ARBITRATION)},
 * {@code ARBITRATION -> (RESOLVED | REJECTED | WITHDRAWN)}. Khong co duong lui (vd AGREED khong
 * the quay lai NEGOTIATING) - xem Complaint.java.
 */
public enum ComplaintStatus {
    NEGOTIATING,
    AGREED,
    WITHDRAWN,
    ARBITRATION,
    RESOLVED,
    REJECTED
}
