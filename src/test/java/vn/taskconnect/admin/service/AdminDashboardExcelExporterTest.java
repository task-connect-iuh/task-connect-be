package vn.taskconnect.admin.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import vn.taskconnect.admin.api.DashboardGranularity;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse.RevenueStats;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse.TaskBookingStats;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse.UserStats;
import vn.taskconnect.admin.dto.response.TimeSeriesPoint;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.task.api.TaskStatus;

/** Dam bao workbook xuat ra mo lai duoc va dung 4 sheet theo README muc 7 (khong chi la ko throw). */
class AdminDashboardExcelExporterTest {

    @Test
    void should_produceFourReadableSheets_when_exportingStats() throws Exception {
        AdminDashboardExcelExporter exporter = new AdminDashboardExcelExporter(
                Clock.fixed(Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC));

        List<TimeSeriesPoint> series = List.of(new TimeSeriesPoint("01/11", 2, 100_000L));
        AdminDashboardStatsResponse stats = new AdminDashboardStatsResponse(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 1), DashboardGranularity.DAY,
                new UserStats(2, series),
                new TaskBookingStats(1, 1, series, series,
                        Map.of(TaskStatus.OPEN, 1L, TaskStatus.COMPLETED, 0L),
                        Map.of(BookingStatus.COMPLETED, 1L)),
                new RevenueStats(1, 200_000L, 100_000L, series));

        byte[] bytes = exporter.export(stats);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(4);
            assertThat(workbook.getSheet("Tổng quan")).isNotNull();
            assertThat(workbook.getSheet("Người dùng")).isNotNull();
            assertThat(workbook.getSheet("Task & Booking")).isNotNull();
            assertThat(workbook.getSheet("Doanh thu")).isNotNull();
            assertThat(workbook.getSheet("Doanh thu").getRow(1).getCell(2).getNumericCellValue())
                    .isEqualTo(100_000L);
        }
    }
}
