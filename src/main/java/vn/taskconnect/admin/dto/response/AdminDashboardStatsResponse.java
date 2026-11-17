package vn.taskconnect.admin.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import vn.taskconnect.admin.api.DashboardGranularity;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.task.api.TaskStatus;

/**
 * Payload day du cho GET /api/v1/admin/dashboard/stats - khop dung cau truc JSON trong
 * design_handoff_admin_dashboard/README.md muc 2. Dung lai nguyen ven cho ca Excel export
 * (AdminDashboardExcelExporter nhan chinh record nay).
 */
public record AdminDashboardStatsResponse(
        LocalDate from,
        LocalDate to,
        DashboardGranularity granularity,
        UserStats users,
        TaskBookingStats taskBooking,
        RevenueStats revenue
) {

    /** {@code series}: chi dung count (User moi khong co "amount"). */
    public record UserStats(long totalNew, List<TimeSeriesPoint> series) {
    }

    /**
     * {@code taskStatusDistribution}/{@code bookingStatusDistribution}: anh chup HIEN TAI, khong
     * loc theo from/to (xem README muc 2) - du moi gia tri enum ke ca 0.
     */
    public record TaskBookingStats(
            long totalNewTasks,
            long totalNewBookings,
            List<TimeSeriesPoint> taskSeries,
            List<TimeSeriesPoint> bookingSeries,
            Map<TaskStatus, Long> taskStatusDistribution,
            Map<BookingStatus, Long> bookingStatusDistribution
    ) {
    }

    /**
     * {@code totalPlatformFee}/{@code totalFeeBase}: so uoc tinh, tinh lai tu feeBaseAmount x
     * platformFeeRate cua tung booking COMPLETED (chua gom chi phi phat sinh da duyet) - xem
     * Javadoc BookingFacade.listCompletedBookingRevenuePoints().
     */
    public record RevenueStats(
            long completedBookings,
            long totalFeeBase,
            long totalPlatformFee,
            List<TimeSeriesPoint> series
    ) {
    }
}
