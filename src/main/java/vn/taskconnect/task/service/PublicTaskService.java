package vn.taskconnect.task.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.dto.response.PublicTaskItemResponse;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;

/**
 * Doc cong viec dang OPEN cho KHACH chua dang nhap (che do khach, 2026-11-12). Chi doc, khong can principal, nen
 * khong loc theo viec cua minh / don ung tuyen dang chan nhu browseOpenTasks() - va tra PublicTaskItemResponse
 * (whitelist truong an toan), khong bao gio tra Task/TaskFeedItemResponse.
 */
@Service
public class PublicTaskService {

    /** Tran so viec tra ve moi lan goi danh sach - chan khach keo ca bang viec trong 1 request. */
    static final int MAX_RESULTS = 30;

    private final TaskRepository taskRepository;
    private final UserFacade userFacade;
    private final Clock clock;

    public PublicTaskService(TaskRepository taskRepository, UserFacade userFacade, Clock clock) {
        this.taskRepository = taskRepository;
        this.userFacade = userFacade;
        this.clock = clock;
    }

    /** Danh sach viec OPEN moi nhat truoc, loc tuy chon theo danh muc va tu khoa trong tieu de, toi da MAX_RESULTS dong. */
    @Transactional(readOnly = true)
    public List<PublicTaskItemResponse> listOpenTasks(UUID categoryId, String keyword) {
        List<Task> tasks = categoryId != null
                ? taskRepository.findByStatusAndCategoryIdOrderByCreatedAtDesc(TaskStatus.OPEN, categoryId)
                : taskRepository.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN);
        // Viec da qua gio hen khong con hien cho khach (2026-11-13), dong bo voi feed cua Tasker.
        Instant now = clock.instant();
        tasks = tasks.stream().filter(task -> task.getScheduledAt() == null || task.getScheduledAt().isAfter(now)).toList();
        if (keyword != null && !keyword.isBlank()) {
            String needle = keyword.trim().toLowerCase(Locale.ROOT);
            tasks = tasks.stream().filter(task -> task.getTitle().toLowerCase(Locale.ROOT).contains(needle)).toList();
        }
        if (tasks.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> categoryNameById = activeCategoryNameById();
        return tasks.stream().limit(MAX_RESULTS).map(task -> toItem(task, categoryNameById)).toList();
    }

    /** Chi tiet 1 viec dang OPEN; khong ton tai hoac khong con OPEN thi TASK_NOT_FOUND (khong lo ly do that). */
    @Transactional(readOnly = true)
    public PublicTaskItemResponse getOpenTask(UUID taskId) {
        Task task = taskRepository.findByIdAndStatus(taskId, TaskStatus.OPEN)
                .filter(candidate -> candidate.getScheduledAt() == null || candidate.getScheduledAt().isAfter(clock.instant()))
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        return toItem(task, activeCategoryNameById());
    }

    /** Anh xa Task -> DTO khach, chi copy dung cac truong whitelist cua PublicTaskItemResponse. */
    private PublicTaskItemResponse toItem(Task task, Map<UUID, String> categoryNameById) {
        return new PublicTaskItemResponse(task.getId(), task.getCategoryId(), categoryNameById.get(task.getCategoryId()),
                task.getTitle(), task.getDescription(), task.getSuppliesStatus(), task.getBudgetAmount(),
                task.getScheduledAt(), task.getCreatedAt());
    }

    /** Ten danh muc dich vu dang hoat dong theo id - cung nguon voi TaskApplicationService. */
    private Map<UUID, String> activeCategoryNameById() {
        return userFacade.listActiveServiceCategories().stream()
                .collect(Collectors.toMap(ServiceCategorySummary::id, ServiceCategorySummary::name));
    }
}
