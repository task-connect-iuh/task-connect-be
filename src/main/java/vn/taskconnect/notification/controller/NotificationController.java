package vn.taskconnect.notification.controller;

import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.common.response.PageResponse;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.dto.response.NotificationItemResponse;
import vn.taskconnect.notification.service.NotificationQueryService;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;

/**
 * Endpoint trang "Thong bao" (UC17) cua chinh tai khoan dang dang nhap - khong @PreAuthorize
 * theo role rieng, ca Poster lan Tasker deu xem duoc thong bao cua chinh minh (loc theo
 * principal.accountId(), khong nhan accountId tu client).
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationQueryService queryService;

    public NotificationController(NotificationQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * Danh sach thong bao cua chinh minh, phan trang, moi nhat truoc - unreadOnly=true cho tab "Chua doc",
     * role=POSTER/TASKER cho chip "Dang viec"/"Nhan viec" (bo trong = moi vai tro).
     */
    @GetMapping
    public ApiResponse<PageResponse<NotificationItemResponse>> list(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) NotificationRecipientRole role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(queryService.list(principal.accountId(), unreadOnly, role,
                PageRequest.of(page, Math.min(size, 100)))));
    }

    /** So badge chuong hien tai cua chinh minh - goi lai thuong xuyen tu FE, tach rieng khoi list() cho nhe. */
    @GetMapping("/unread-count")
    public ApiResponse<Long> unreadCount(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(queryService.unreadCount(principal.accountId()));
    }

    /** Danh dau 1 thong bao da doc - xem Javadoc NotificationQueryService.markRead(). */
    @PostMapping("/{notificationId}/read")
    public ApiResponse<Void> markRead(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID notificationId) {
        queryService.markRead(principal.accountId(), notificationId);
        return ApiResponse.ok(null);
    }

    /** "Danh dau da doc het" trong mockup - danh dau toan bo thong bao chua doc cua chinh minh. */
    @PostMapping("/read-all")
    public ApiResponse<Void> markAllRead(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        queryService.markAllRead(principal.accountId());
        return ApiResponse.ok(null);
    }
}
