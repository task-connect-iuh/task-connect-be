package vn.taskconnect.booking.api.dto;

/**
 * Chi so hieu suat cua 1 Tasker cho ho so cong khai (yeu cau nguoi dung 2026-11-10).
 *
 * @param completedCount        so viec da hoan tat = Poster da xac nhan hoan tat (booking COMPLETED)
 * @param completionRatePercent % hoan tat chi tinh viec da xong (2026-11-15): viec dang lam do khong vao mau so; hien
 *                              chua co trang thai that bai cua Tasker nen = 100 khi completedCount > 0, null khi chua co
 *                              viec nao xong
 * @param onTimeRatePercent     % dung gio = so lan den dung gio hoac truoc gio hen / so lan co ghi nhan gio den,
 *                              lam tron so nguyen; null khi chua co du lieu (chi tinh tu booking tao sau V111)
 */
public record TaskerPerformance(long completedCount, Integer completionRatePercent, Integer onTimeRatePercent) {
}
