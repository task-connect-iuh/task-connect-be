package vn.taskconnect.admin.controller;

import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.admin.api.DashboardGranularity;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse;
import vn.taskconnect.admin.service.AdminDashboardExcelExporter;
import vn.taskconnect.admin.service.AdminDashboardService;
import vn.taskconnect.common.response.ApiResponse;

/**
 * Trang "Tong quan" cua Admin - thong ke Nguoi dung/Task/Booking/Doanh thu theo
 * Ngay/Thang/Quy/Nam, xem design_handoff_admin_dashboard/README.md muc 1-2.
 */
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AdminDashboardService dashboardService;
    private final AdminDashboardExcelExporter excelExporter;

    public AdminDashboardController(AdminDashboardService dashboardService,
            AdminDashboardExcelExporter excelExporter) {
        this.dashboardService = dashboardService;
        this.excelExporter = excelExporter;
    }

    @GetMapping("/stats")
    public ApiResponse<AdminDashboardStatsResponse> stats(@RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam DashboardGranularity granularity) {
        return ApiResponse.ok(dashboardService.getStats(from, to, granularity));
    }

    /** Xuat cung so lieu cua {@link #stats} ra workbook 4 sheet, xem README muc 7. */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam DashboardGranularity granularity) {
        AdminDashboardStatsResponse report = dashboardService.getStats(from, to, granularity);
        byte[] workbook = excelExporter.export(report);
        String filename = "thong-ke-admin-" + from + "_" + to + ".xlsx";
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(workbook);
    }
}
