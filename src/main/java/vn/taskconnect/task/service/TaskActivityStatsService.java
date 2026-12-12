package vn.taskconnect.task.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.dto.response.ApplicationActivityStatsResponse;
import vn.taskconnect.task.entity.TaskApplication;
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

    /**
     * Viec da het giai doan nhan ung vien - tap tinh "ung tuyen trung binh moi viec" (2026-11-18): bo viec con OPEN (chua
     * kip co don, 0 chua phai ket qua cuoi) va viec bi Poster huy (huy som/nham lam lech so); giu EXPIRED vi het han ma
     * khong ai ung tuyen la 0 that.
     */
    private static final List<TaskStatus> APPLICANT_WINDOW_CLOSED_STATUSES = List.of(TaskStatus.ASSIGNED,
            TaskStatus.COMPLETED, TaskStatus.CLOSED, TaskStatus.EXPIRED);

    private final TaskApplicationRepository applicationRepository;
    private final TaskRepository taskRepository;
    private final BookingFacade bookingFacade;

    public TaskActivityStatsService(TaskApplicationRepository applicationRepository, TaskRepository taskRepository,
            BookingFacade bookingFacade) {
        this.applicationRepository = applicationRepository;
        this.taskRepository = taskRepository;
        this.bookingFacade = bookingFacade;
    }

    /** Tinh ca hai nhom chi so cho 1 tai khoan (vai Tasker va vai Poster); FE chon nhom theo vai dang xem. */
    @Transactional(readOnly = true)
    public ApplicationActivityStatsResponse getStats(UUID accountId) {
        // Don THANG luong "Chon nguoi nay" (UC11) GIU NGUYEN PENDING (dau hieu "da thang" la co booking, xem
        // TaskApplicationService.confirm()), nen phai cong them vao ca tu so lan mau so - chi dem ACCEPTED (gia tri cu)
        // thi Tasker da duoc chon van ra "—" / 0%.
        long wonViaBooking = countWonPendingApplications(accountId);
        long decided = applicationRepository.countTaskerApplicationsByStatuses(accountId,
                TaskApplicationInitiator.TASKER, DECIDED_STATUSES) + wonViaBooking;
        long accepted = applicationRepository.countTaskerApplicationsByStatuses(accountId,
                TaskApplicationInitiator.TASKER, ACCEPTED_STATUSES) + wonViaBooking;

        long publishedTasks = taskRepository.countByPosterIdAndStatusIn(accountId, APPLICANT_WINDOW_CLOSED_STATUSES);
        long applicationsReceived = applicationRepository.countApplicationsReceivedByPoster(accountId,
                APPLICANT_WINDOW_CLOSED_STATUSES, TaskApplicationInitiator.TASKER, APPLIED_STATUSES);

        return new ApplicationActivityStatsResponse(decided, accepted, successRatePercent(accepted, decided),
                publishedTasks, applicationsReceived, averagePerTask(applicationsReceived, publishedTasks));
    }

    /**
     * So don Tasker tu ung tuyen con o PENDING nhung da duoc Poster chon: co booking dang song. PENDING_ESCROW
     * (Poster chua thanh toan) va CANCELLED (escrow het han) chua/khong con tinh la da duoc nhan viec.
     */
    private long countWonPendingApplications(UUID accountId) {
        return applicationRepository.findByTaskerIdAndStatusIn(accountId, List.of(TaskApplicationStatus.PENDING)).stream()
                .filter(a -> a.getInitiatedBy() == TaskApplicationInitiator.TASKER && a.getExternalInviteRef() == null)
                .map(TaskApplication::getId)
                .filter(id -> bookingFacade.findByApplicationId(id)
                        .map(b -> b.status() != BookingStatus.PENDING_ESCROW && b.status() != BookingStatus.CANCELLED)
                        .orElse(false))
                .count();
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
