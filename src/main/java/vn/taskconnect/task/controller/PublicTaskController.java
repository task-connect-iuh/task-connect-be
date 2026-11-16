package vn.taskconnect.task.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.task.dto.response.PublicTaskItemResponse;
import vn.taskconnect.task.service.PublicTaskService;

/**
 * Endpoint cong khai cho KHACH chua dang nhap (che do khach, 2026-11-12) - chi 2 GET doc cong viec dang OPEN,
 * khong @PreAuthorize vi duoc mo tuong minh trong SecurityConfig.PUBLIC_ENDPOINTS (dung method GET + duong dan,
 * khong mo ca /api/v1/public/**). Du lieu tra ve la PublicTaskItemResponse da an vi tri va thong tin Poster.
 */
@RestController
@RequestMapping("/api/v1/public/tasks")
public class PublicTaskController {

    private final PublicTaskService publicTaskService;

    public PublicTaskController(PublicTaskService publicTaskService) {
        this.publicTaskService = publicTaskService;
    }

    /** Danh sach viec dang mo cho khach duyet, loc tuy chon theo danh muc va tu khoa trong tieu de. */
    @GetMapping
    public ApiResponse<List<PublicTaskItemResponse>> listOpenTasks(@RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(publicTaskService.listOpenTasks(categoryId, keyword));
    }

    /** Chi tiet 1 viec dang mo cho khach. */
    @GetMapping("/{taskId}")
    public ApiResponse<PublicTaskItemResponse> getOpenTask(@PathVariable UUID taskId) {
        return ApiResponse.ok(publicTaskService.getOpenTask(taskId));
    }
}
