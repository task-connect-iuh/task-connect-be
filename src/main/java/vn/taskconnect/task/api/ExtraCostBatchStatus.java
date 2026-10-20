package vn.taskconnect.task.api;

/**
 * Trang thai 1 batch chi phi phat sinh (task_extra_cost_batches) - quyet dinh nguoi dung
 * 2026-10-02. PENDING khi vua dang, Tasker co the Thu hoi (WITHDRAWN); Poster quyet dinh Dong y
 * (APPROVED, cong them vao requiredTotal) hoac Tu choi (REJECTED). Khong co duong quay lai tu 4
 * trang thai ket thuc (APPROVED/REJECTED/WITHDRAWN/EXPIRED) ve PENDING.
 *
 * <p>EXPIRED them 2026-10-14 (quyet dinh nguoi dung, dong OPEN-QUESTIONS.md "Het han thanh toan
 * chi phi phat sinh") - APPROVED ma phien "Nap" lien quan het han admin.system_parameters.
 * escrow_payment_timeout_minutes ma Poster chua thanh toan thi coi nhu Poster khong dong y nua,
 * tu dong chuyen ve EXPIRED (khong tru requiredTotal nua, xem TaskExtraCostService.buildSummary()
 * - revert "lazy" ngay trong lan doc tiep theo, khong can job nen rieng, xem Javadoc method do).
 */
public enum ExtraCostBatchStatus {
    PENDING,
    APPROVED,
    REJECTED,
    WITHDRAWN,
    EXPIRED
}
