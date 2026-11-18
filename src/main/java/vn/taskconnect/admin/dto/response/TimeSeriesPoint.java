package vn.taskconnect.admin.dto.response;

/**
 * 1 diem tren bieu do time-series dung chung cho moi khoi so lieu cua trang Tong quan Admin (xem
 * design_handoff_admin_dashboard/README.md muc 2). {@code count}: so luong (user/task/booking moi,
 * hoac so booking hoan tat voi doanh thu). {@code amount}: chi co nghia voi doanh thu (tong phi
 * nen tang VND), bang 0 o moi series khac.
 */
public record TimeSeriesPoint(String label, long count, long amount) {
}
