package vn.taskconnect.task.api;

/**
 * Trang thai 1 batch chi phi phat sinh (task_extra_cost_batches) - quyet dinh nguoi dung
 * 2026-10-02. PENDING khi vua dang (Tasker de xuat KHOANG GIA min/max), Tasker co the Thu hoi
 * (WITHDRAWN); Poster quyet dinh Dong y khoang gia (APPROVED) hoac Tu choi (REJECTED). Khong co
 * duong quay lai tu cac trang thai ket thuc (CONFIRMED/REJECTED/WITHDRAWN/EXPIRED) ve PENDING.
 *
 * <p>CONFIRMED them 2026-10-29 (yeu cau nguoi dung, mo hinh "khoang gia + xac nhan" kieu
 * Instacart/Grab) - APPROVED chi la duyet KHOANG GIA, CHUA cong vao requiredTotal; Tasker phai di
 * mua roi goi confirmPrice() voi gia THUC TE (kem hoa don) nam trong khoang da duyet thi batch moi
 * chuyen CONFIRMED va luc nay moi thuc su cong vao requiredTotal/duoc Poster thanh toan (xem
 * TaskExtraCostBatch.confirmPrice(), TaskExtraCostService.buildSummary()).
 *
 * <p>EXPIRED dung cho 2 truong hop lazy-revert (khong co job nen rieng, xem Javadoc
 * TaskExtraCostService.buildSummary()): (1) APPROVED qua confirmDeadlineAt (6h) ma Tasker chua
 * confirmPrice() - quyet dinh nguoi dung 2026-10-29; (2) CONFIRMED ma phien "Nap" lien quan het
 * han admin.system_parameters.escrow_payment_timeout_minutes ma Poster chua thanh toan - quyet
 * dinh nguoi dung 2026-10-14 (dong OPEN-QUESTIONS.md "Het han thanh toan chi phi phat sinh").
 */
public enum ExtraCostBatchStatus {
    PENDING,
    APPROVED,
    CONFIRMED,
    REJECTED,
    WITHDRAWN,
    EXPIRED
}
