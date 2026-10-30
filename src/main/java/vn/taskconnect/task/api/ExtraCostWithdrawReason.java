package vn.taskconnect.task.api;

/**
 * Ly do Tasker tu huy 1 batch chi phi phat sinh dang APPROVED (gia thuc te lech khoang da duyet) -
 * yeu cau nguoi dung 2026-10-29. Bat buoc chon khi huy luc APPROVED, tuy chon khi huy luc PENDING
 * (giu hanh vi withdraw cu). OTHER bat buoc kem reasonNote tu do (xem TaskExtraCostBatch.withdraw()).
 */
public enum ExtraCostWithdrawReason {
    OUT_OF_STOCK,
    WRONG_SPEC,
    PRICE_MISMATCH,
    OTHER
}
