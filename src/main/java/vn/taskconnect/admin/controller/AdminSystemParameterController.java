package vn.taskconnect.admin.controller;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.admin.api.dto.SystemParameterChangeSummary;
import vn.taskconnect.admin.api.dto.SystemParameterSummary;
import vn.taskconnect.admin.dto.request.UpdateSystemParameterRequest;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.common.response.PageResponse;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Man "Tham so he thong" cua Admin - sua 6 tham so nghiep vu dang nam trong system_parameters,
 * co validate min/max, buoc, ly do bat buoc va optimistic lock qua version (xem
 * design_handoff_system_parameters/README.md muc 2.4). CHI Admin dung ({@code hasRole('ADMIN')}).
 * Khac GET /api/v1/system-parameters (SystemParametersController, doc cong khai cho moi tai
 * khoan, dung cho Chat/Task/Booking) - route nay rieng cho man quan tri, co ca sua va lich su.
 */
@RestController
@RequestMapping("/api/v1/admin/system-parameters")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSystemParameterController {

    private final AdminFacade adminFacade;

    public AdminSystemParameterController(AdminFacade adminFacade) {
        this.adminFacade = adminFacade;
    }

    @GetMapping
    public ApiResponse<List<SystemParameterSummary>> list() {
        return ApiResponse.ok(adminFacade.listSystemParameters());
    }

    @GetMapping("/{key}")
    public ApiResponse<SystemParameterSummary> get(@PathVariable String key) {
        return ApiResponse.ok(adminFacade.getSystemParameter(key));
    }

    @GetMapping("/{key}/changes")
    public ApiResponse<PageResponse<SystemParameterChangeSummary>> changes(@PathVariable String key,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(
                adminFacade.listSystemParameterChanges(key, PageRequest.of(page, Math.min(size, 100))));
    }

    /** Doi gia tri 1 tham so - ap dung ngay cho giao dich moi, khong anh huong giao dich/booking da tao truoc (xem snapshot semantics trong handoff muc 2.3). */
    @PutMapping("/{key}")
    public ApiResponse<SystemParameterSummary> update(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable String key, @RequestBody UpdateSystemParameterRequest request) {
        SystemParameterSummary summary = adminFacade.updateSystemParameter(key, request.value(), request.reason(),
                request.version(), principal.accountId());
        return ApiResponse.ok(summary, "Đã cập nhật tham số.");
    }
}
