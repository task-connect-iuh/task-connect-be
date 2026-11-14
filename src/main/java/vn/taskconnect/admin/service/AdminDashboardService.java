package vn.taskconnect.admin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import vn.taskconnect.admin.api.DashboardGranularity;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse.RevenueStats;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse.TaskBookingStats;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse.UserStats;
import vn.taskconnect.admin.dto.response.TimeSeriesPoint;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.dto.BookingRevenuePoint;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.TaskFacade;

/**
 * Gom nhom so lieu cho trang Tong quan Admin theo Ngay/Thang/Quy/Nam - xem
 * design_handoff_admin_dashboard/README.md muc 3. Cac *Facade chi tra ve timestamp tho ({@code
 * List<Instant>}) hoac snapshot dem theo trang thai ({@code Map<..., Long>}); toan bo logic
 * "bucket" nam DUY NHAT o day de khong lap lai o nhieu module (xem Context cua plan lam dashboard).
 *
 * <p>Gio he thong la UTC ({@link vn.taskconnect.common.config.TimeConfig}) nhung nghiep vu la VN
 * - moi Instant deu quy ve {@link LocalDate} theo {@link #VN} truoc khi bucket.
 */
@Service
public class AdminDashboardService {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final long MAX_RANGE_YEARS = 5;

    private final AuthFacade authFacade;
    private final TaskFacade taskFacade;
    private final BookingFacade bookingFacade;
    private final Clock clock;

    public AdminDashboardService(AuthFacade authFacade, TaskFacade taskFacade, BookingFacade bookingFacade,
            Clock clock) {
        this.authFacade = authFacade;
        this.taskFacade = taskFacade;
        this.bookingFacade = bookingFacade;
        this.clock = clock;
    }

    /**
     * Xay AdminDashboardStatsResponse cho khoang {@code [from, to]} (ca hai dau inclusive, theo
     * gio VN) va muc gom nhom da chon. Nem BusinessException(VALIDATION_FAILED) neu khoang khong
     * hop le (xem {@link #validateRange}).
     */
    public AdminDashboardStatsResponse getStats(LocalDate from, LocalDate to, DashboardGranularity granularity) {
        validateRange(from, to);
        Instant fromInstant = from.atStartOfDay(VN).toInstant();
        Instant toExclusiveInstant = to.plusDays(1).atStartOfDay(VN).toInstant();

        List<LocalDate> bucketAnchors = buildBucketAnchors(from, to, granularity);
        Map<LocalDate, Integer> anchorIndex = new HashMap<>();
        for (int i = 0; i < bucketAnchors.size(); i++) {
            anchorIndex.put(bucketAnchors.get(i), i);
        }
        List<String> labels = bucketAnchors.stream().map(anchor -> label(anchor, granularity, from, to)).toList();

        long[] userCounts = new long[bucketAnchors.size()];
        for (Instant timestamp : authFacade.listAccountCreatedTimestamps(fromInstant, toExclusiveInstant)) {
            userCounts[bucketIndex(timestamp, granularity, anchorIndex)]++;
        }

        long[] taskCounts = new long[bucketAnchors.size()];
        for (Instant timestamp : taskFacade.listTaskCreatedTimestamps(fromInstant, toExclusiveInstant)) {
            taskCounts[bucketIndex(timestamp, granularity, anchorIndex)]++;
        }

        long[] bookingCounts = new long[bucketAnchors.size()];
        for (Instant timestamp : bookingFacade.listBookingCreatedTimestamps(fromInstant, toExclusiveInstant)) {
            bookingCounts[bucketIndex(timestamp, granularity, anchorIndex)]++;
        }

        long[] revenueCounts = new long[bucketAnchors.size()];
        long[] revenueAmounts = new long[bucketAnchors.size()];
        long totalFeeBase = 0L;
        long totalPlatformFee = 0L;
        List<BookingRevenuePoint> revenuePoints = bookingFacade.listCompletedBookingRevenuePoints(fromInstant,
                toExclusiveInstant);
        for (BookingRevenuePoint point : revenuePoints) {
            int idx = bucketIndex(point.completedAt(), granularity, anchorIndex);
            long fee = BigDecimal.valueOf(point.feeBaseAmount()).multiply(point.platformFeeRate())
                    .setScale(0, RoundingMode.DOWN).longValueExact();
            revenueCounts[idx]++;
            revenueAmounts[idx] += fee;
            totalFeeBase += point.feeBaseAmount();
            totalPlatformFee += fee;
        }

        UserStats userStats = new UserStats(sum(userCounts), toPoints(labels, userCounts, null));
        TaskBookingStats taskBookingStats = new TaskBookingStats(sum(taskCounts), sum(bookingCounts),
                toPoints(labels, taskCounts, null), toPoints(labels, bookingCounts, null),
                taskFacade.countTasksByStatus(), bookingFacade.countBookingsByStatus());
        RevenueStats revenueStats = new RevenueStats(revenuePoints.size(), totalFeeBase, totalPlatformFee,
                toPoints(labels, revenueCounts, revenueAmounts));

        return new AdminDashboardStatsResponse(from, to, granularity, userStats, taskBookingStats, revenueStats);
    }

    /** {@code from <= to}, {@code to} khong vuot hom nay (gio VN), khoang toi da {@value #MAX_RANGE_YEARS} nam. */
    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Khoảng thời gian không hợp lệ.");
        }
        LocalDate today = LocalDate.now(clock.withZone(VN));
        if (to.isAfter(today)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Không thể xem thống kê cho thời điểm trong tương lai.");
        }
        if (ChronoUnit.YEARS.between(from, to) > MAX_RANGE_YEARS) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Khoảng thời gian không được vượt quá " + MAX_RANGE_YEARS + " năm.");
        }
    }

    /** Diem bat dau (anchor) cua moi moc tren bieu do, theo thu tu tang dan - xem bang quy tac bucket o README muc 3. */
    private List<LocalDate> buildBucketAnchors(LocalDate from, LocalDate to, DashboardGranularity granularity) {
        List<LocalDate> anchors = new ArrayList<>();
        LocalDate cursor = bucketAnchor(from, granularity);
        LocalDate lastAnchor = bucketAnchor(to, granularity);
        while (!cursor.isAfter(lastAnchor)) {
            anchors.add(cursor);
            cursor = switch (granularity) {
                case DAY -> cursor.plusDays(1);
                case MONTH -> cursor.plusMonths(1);
                case QUARTER -> cursor.plusMonths(3);
                case YEAR -> cursor.plusYears(1);
            };
        }
        return anchors;
    }

    /** Quy 1 ngay ve diem bat dau cua moc chua no (chinh no voi DAY, dau thang/quy/nam voi cac muc con lai). */
    private LocalDate bucketAnchor(LocalDate date, DashboardGranularity granularity) {
        return switch (granularity) {
            case DAY -> date;
            case MONTH -> date.withDayOfMonth(1);
            case QUARTER -> LocalDate.of(date.getYear(), ((date.getMonthValue() - 1) / 3) * 3 + 1, 1);
            case YEAR -> LocalDate.of(date.getYear(), 1, 1);
        };
    }

    private int bucketIndex(Instant instant, DashboardGranularity granularity, Map<LocalDate, Integer> anchorIndex) {
        LocalDate date = instant.atZone(VN).toLocalDate();
        return anchorIndex.get(bucketAnchor(date, granularity));
    }

    /**
     * Nhan hien thi cua 1 moc - xem bang quy tac o README muc 3. DAY dung {@code dd/MM/yyyy} thay
     * {@code dd/MM} khi khoang loc vuot 1 nam duong lich (tranh trung nhan giua cac nam).
     */
    private String label(LocalDate anchor, DashboardGranularity granularity, LocalDate from, LocalDate to) {
        return switch (granularity) {
            case DAY -> ChronoUnit.DAYS.between(from, to) > 365
                    ? String.format("%02d/%02d/%04d", anchor.getDayOfMonth(), anchor.getMonthValue(), anchor.getYear())
                    : String.format("%02d/%02d", anchor.getDayOfMonth(), anchor.getMonthValue());
            case MONTH -> String.format("%02d/%04d", anchor.getMonthValue(), anchor.getYear());
            case QUARTER -> String.format("Q%d/%d", (anchor.getMonthValue() - 1) / 3 + 1, anchor.getYear());
            case YEAR -> String.valueOf(anchor.getYear());
        };
    }

    private List<TimeSeriesPoint> toPoints(List<String> labels, long[] counts, long[] amounts) {
        List<TimeSeriesPoint> points = new ArrayList<>(labels.size());
        for (int i = 0; i < labels.size(); i++) {
            points.add(new TimeSeriesPoint(labels.get(i), counts[i], amounts == null ? 0L : amounts[i]));
        }
        return points;
    }

    private long sum(long[] values) {
        long total = 0L;
        for (long value : values) {
            total += value;
        }
        return total;
    }
}
