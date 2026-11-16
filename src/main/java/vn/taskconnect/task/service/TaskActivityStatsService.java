package vn.taskconnect.task.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.dto.response.ApplicationActivityStatsResponse;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskRepository;

/**
 * Chi so hoat dong ung tuyen cho man "Hieu qua ho so" (yeu cau nguoi dung 2026-11-11): ty le nhan viec thanh cong cua
 * Tasker va so ung tuyen trung binh moi viec cua Poster. Dinh nghia da chot voi nguoi dung - xem Javadoc
 * ApplicationActivityStatsResponse.
 */
@Service
public class TaskActivityStatsService {

    /** Don Tasker tu ung tuyen da co ket qua - mau so cua ty le nhan viec (don cho/da rut/hoi tham/loi moi bi bo qua). */
    private static final List<TaskApplicationStatus> DECIDED_STATUSES = List.of(TaskApplicationStatus.ACCEPTED,
            TaskApplicationStatus.REJECTED, TaskApplicationStatus.REJECTED_AUTO);

    /** Don duoc chon - tu so cua ty le nhan viec. */
    private static final List<TaskApplicationStatus> ACCEPTED_STATUSES = List.of(TaskApplicationStatus.ACCEPTED);

    /**
     * Moi trang thai cua mot don Tasker TU UNG TUYEN (ke ca da rut/da huy) - tru INQUIRING (hoi them), INVITED/DECLINED/
     * INVITE_EXPIRED (loi moi cua Poster): tong "ung tuyen" ma mot viec nhan duoc.
     */
    private static final List<TaskApplicationStatus> APPLIED_STATUSES = List.of(TaskApplicationStatus.PENDING,
            TaskApplicationStatus.ACCEPTED, TaskApplicationStatus.REJECTED, TaskApplicationStatus.NEEDS_RECONFIRM,
            TaskApplicationStatus.WITHDRAWN, TaskApplicationStatus.REJECTED_AUTO, TaskApplicationStatus.CANCELLED,
            TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);

    /** Viec chua tung len OPEN thi khong tinh vao "viec da dang": dang cho duyet (buoc tu dong) hoac bi Admin tu choi. */
    private static final List<TaskStatus> NOT_PUBLISHED_STATUSES = List.of(TaskStatus.PENDING_REVIEW, TaskStatus.REJECTED);

    private final TaskApplicationRepository applicationRepository;
    private final TaskRepository taskRepository;

    public TaskActivityStatsService(TaskApplicationRepository applicationRepository, TaskRepository taskRepository) {
        this.applicationRepository = applicationRepository;
        this.taskRepository = taskRepository;
    }

    /** Tinh ca hai nhom chi so cho 1 tai khoan (vai Tasker va vai Poster); FE chon nhom theo vai dang xem. */
    @Transactional(readOnly = true)
    public ApplicationActivityStatsResponse getStats(UUID accountId) {
        long decided = applicationRepository.countTaskerApplicationsByStatuses(accountId,
                TaskApplicationInitiator.TASKER, DECIDED_STATUSES);
        long accepted = applicationRepository.countTaskerApplicationsByStatuses(accountId,
                TaskApplicationInitiator.TASKER, ACCEPTED_STATUSES);

        long publishedTasks = taskRepository.countByPosterIdAndStatusNotIn(accountId, NOT_PUBLISHED_STATUSES);
        long applicationsReceived = applicationRepository.countApplicationsReceivedByPoster(accountId,
                TaskApplicationInitiator.TASKER, APPLIED_STATUSES);

        return new ApplicationActivityStatsResponse(decided, accepted, successRatePercent(accepted, decided),
                publishedTasks, applicationsReceived, averagePerTask(applicationsReceived, publishedTasks));
    }

    /** Phan tram lam tron so nguyen cua accepted/decided; null khi decided = 0 (chua co du lieu, UI hien "—"). */
    static Integer successRatePercent(long accepted, long decided) {
        return decided == 0 ? null : (int) Math.round(accepted * 100.0 / decided);
    }

    /** Trung binh don/viec lam tron 1 chu so thap phan; null khi chua co viec nao (tranh chia cho 0). */
    static Double averagePerTask(long applications, long tasks) {
        if (tasks == 0) {
            return null;
        }
        return BigDecimal.valueOf(applications).divide(BigDecimal.valueOf(tasks), 1, RoundingMode.HALF_UP).doubleValue();
    }
}
