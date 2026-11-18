package vn.taskconnect.admin.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse;
import vn.taskconnect.admin.dto.response.TimeSeriesPoint;

/**
 * Xuat workbook 4 sheet (Tong quan, Nguoi dung, Task &amp; Booking, Doanh thu) tu
 * {@link AdminDashboardStatsResponse} - khop dung layout o design_handoff_admin_dashboard/README.md
 * muc 7. So lieu phai KHOP dung so tren trang voi cung filter nen dung lai chinh record nay, khong
 * tinh lai gi them.
 */
@Service
public class AdminDashboardExcelExporter {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIMESTAMP_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final Clock clock;

    public AdminDashboardExcelExporter(Clock clock) {
        this.clock = clock;
    }

    public byte[] export(AdminDashboardStatsResponse stats) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            CellStyle headerStyle = headerStyle(workbook);
            CellStyle currencyStyle = currencyStyle(workbook);

            writeOverviewSheet(workbook, stats, headerStyle, currencyStyle);
            writeUserSheet(workbook, stats, headerStyle);
            writeTaskBookingSheet(workbook, stats, headerStyle);
            writeRevenueSheet(workbook, stats, headerStyle, currencyStyle);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Không thể xuất file Excel thống kê.", e);
        }
    }

    private void writeOverviewSheet(XSSFWorkbook workbook, AdminDashboardStatsResponse stats, CellStyle headerStyle,
            CellStyle currencyStyle) {
        Sheet sheet = workbook.createSheet("Tổng quan");
        long completedBookings = stats.revenue().completedBookings();
        long avgFeePerBooking = completedBookings == 0 ? 0L : stats.revenue().totalPlatformFee() / completedBookings;

        int rowIdx = 0;
        rowIdx = writeLabelValueRow(sheet, rowIdx, headerStyle,
                "Khoảng thời gian", stats.from().format(DATE_FMT) + " – " + stats.to().format(DATE_FMT));
        rowIdx = writeLabelValueRow(sheet, rowIdx, headerStyle, "Gom nhóm", vietnameseGranularity(stats.granularity()));
        rowIdx = writeLabelValueRow(sheet, rowIdx, headerStyle, "Người dùng mới", stats.users().totalNew());
        rowIdx = writeLabelValueRow(sheet, rowIdx, headerStyle, "Task mới", stats.taskBooking().totalNewTasks());
        rowIdx = writeLabelValueRow(sheet, rowIdx, headerStyle, "Booking mới", stats.taskBooking().totalNewBookings());
        rowIdx = writeLabelValueRow(sheet, rowIdx, headerStyle, "Booking hoàn tất", completedBookings);
        rowIdx = writeLabelValueCurrencyRow(sheet, rowIdx, headerStyle, currencyStyle,
                "Tổng giá trị giao dịch tính phí", stats.revenue().totalFeeBase());
        rowIdx = writeLabelValueCurrencyRow(sheet, rowIdx, headerStyle, currencyStyle,
                "Tổng phí nền tảng (ước tính)", stats.revenue().totalPlatformFee());
        rowIdx = writeLabelValueCurrencyRow(sheet, rowIdx, headerStyle, currencyStyle, "Phí TB/booking",
                avgFeePerBooking);

        Row noteRow = sheet.createRow(rowIdx++);
        noteRow.createCell(0)
                .setCellValue("Số ước tính dựa trên feeBaseAmount × platformFeeRate từng booking, chưa gồm chi phí phát sinh đã duyệt.");

        Row exportedAtRow = sheet.createRow(rowIdx);
        exportedAtRow.createCell(0).setCellValue("Thời điểm xuất (giờ VN)");
        exportedAtRow.createCell(1).setCellValue(clock.instant().atZone(VN).format(TIMESTAMP_FMT));

        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
    }

    private int writeLabelValueRow(Sheet sheet, int rowIdx, CellStyle headerStyle, String label, long value) {
        Row row = sheet.createRow(rowIdx);
        Cell labelCell = row.createCell(0);
        labelCell.setCellValue(label);
        labelCell.setCellStyle(headerStyle);
        row.createCell(1).setCellValue(value);
        return rowIdx + 1;
    }

    private int writeLabelValueRow(Sheet sheet, int rowIdx, CellStyle headerStyle, String label, String value) {
        Row row = sheet.createRow(rowIdx);
        Cell labelCell = row.createCell(0);
        labelCell.setCellValue(label);
        labelCell.setCellStyle(headerStyle);
        row.createCell(1).setCellValue(value);
        return rowIdx + 1;
    }

    private int writeLabelValueCurrencyRow(Sheet sheet, int rowIdx, CellStyle headerStyle, CellStyle currencyStyle,
            String label, long value) {
        Row row = sheet.createRow(rowIdx);
        Cell labelCell = row.createCell(0);
        labelCell.setCellValue(label);
        labelCell.setCellStyle(headerStyle);
        Cell valueCell = row.createCell(1);
        valueCell.setCellValue(value);
        valueCell.setCellStyle(currencyStyle);
        return rowIdx + 1;
    }

    private void writeUserSheet(XSSFWorkbook workbook, AdminDashboardStatsResponse stats, CellStyle headerStyle) {
        Sheet sheet = workbook.createSheet("Người dùng");
        writeHeaderRow(sheet, headerStyle, "Mốc", "Người dùng mới");
        int rowIdx = 1;
        for (TimeSeriesPoint point : stats.users().series()) {
            Row row = sheet.createRow(rowIdx++);
            row.createCell(0).setCellValue(point.label());
            row.createCell(1).setCellValue(point.count());
        }
        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
    }

    private void writeTaskBookingSheet(XSSFWorkbook workbook, AdminDashboardStatsResponse stats,
            CellStyle headerStyle) {
        Sheet sheet = workbook.createSheet("Task & Booking");
        writeHeaderRow(sheet, headerStyle, "Mốc", "Task mới", "Booking mới");
        List<TimeSeriesPoint> taskSeries = stats.taskBooking().taskSeries();
        List<TimeSeriesPoint> bookingSeries = stats.taskBooking().bookingSeries();
        int rowIdx = 1;
        for (int i = 0; i < taskSeries.size(); i++) {
            Row row = sheet.createRow(rowIdx++);
            row.createCell(0).setCellValue(taskSeries.get(i).label());
            row.createCell(1).setCellValue(taskSeries.get(i).count());
            row.createCell(2).setCellValue(bookingSeries.get(i).count());
        }

        rowIdx++;
        rowIdx = writeStatusDistributionTable(sheet, rowIdx, headerStyle, "Phân bố trạng thái Task",
                stats.taskBooking().taskStatusDistribution());
        rowIdx++;
        writeStatusDistributionTable(sheet, rowIdx, headerStyle, "Phân bố trạng thái Booking",
                stats.taskBooking().bookingStatusDistribution());

        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
        sheet.autoSizeColumn(2);
    }

    private <E extends Enum<E>> int writeStatusDistributionTable(Sheet sheet, int rowIdx, CellStyle headerStyle,
            String title, Map<E, Long> distribution) {
        Row titleRow = sheet.createRow(rowIdx++);
        titleRow.createCell(0).setCellValue(title);
        writeHeaderRow(sheet, headerStyle, rowIdx, "Trạng thái", "Số lượng", "Tỷ lệ %");
        rowIdx++;
        long total = distribution.values().stream().mapToLong(Long::longValue).sum();
        for (Map.Entry<E, Long> entry : distribution.entrySet()) {
            Row row = sheet.createRow(rowIdx++);
            row.createCell(0).setCellValue(entry.getKey().name());
            row.createCell(1).setCellValue(entry.getValue());
            double ratio = total == 0 ? 0.0 : entry.getValue() * 100.0 / total;
            row.createCell(2).setCellValue(ratio);
        }
        return rowIdx;
    }

    private void writeRevenueSheet(XSSFWorkbook workbook, AdminDashboardStatsResponse stats, CellStyle headerStyle,
            CellStyle currencyStyle) {
        Sheet sheet = workbook.createSheet("Doanh thu");
        writeHeaderRow(sheet, headerStyle, "Mốc", "Booking hoàn tất", "Phí nền tảng (₫)");
        int rowIdx = 1;
        for (TimeSeriesPoint point : stats.revenue().series()) {
            Row row = sheet.createRow(rowIdx++);
            row.createCell(0).setCellValue(point.label());
            row.createCell(1).setCellValue(point.count());
            Cell amountCell = row.createCell(2);
            amountCell.setCellValue(point.amount());
            amountCell.setCellStyle(currencyStyle);
        }
        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
        sheet.autoSizeColumn(2);
    }

    private void writeHeaderRow(Sheet sheet, CellStyle headerStyle, String... headers) {
        writeHeaderRow(sheet, headerStyle, 0, headers);
    }

    private void writeHeaderRow(Sheet sheet, CellStyle headerStyle, int rowIdx, String... headers) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(headerStyle);
        }
    }

    private CellStyle headerStyle(XSSFWorkbook workbook) {
        Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        CellStyle style = workbook.createCellStyle();
        style.setFont(boldFont);
        return style;
    }

    private CellStyle currencyStyle(XSSFWorkbook workbook) {
        DataFormat format = workbook.createDataFormat();
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(format.getFormat("#,##0\" ₫\""));
        return style;
    }

    private String vietnameseGranularity(vn.taskconnect.admin.api.DashboardGranularity granularity) {
        return switch (granularity) {
            case DAY -> "Ngày";
            case MONTH -> "Tháng";
            case QUARTER -> "Quý";
            case YEAR -> "Năm";
        };
    }
}
