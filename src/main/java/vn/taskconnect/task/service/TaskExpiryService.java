package vn.taskconnect.task.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.event.TaskExpiredEvent;
import vn.taskconnect.task.api.event.TaskOverdueEvent;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskRepository;

/**
 * Xu ly viec OPEN qua gio hen ma chua giao ai (quyet dinh nguoi dung 2026-11-13) - logic that cua
 * TaskExpiryJob, quet dinh ky:
 * <ul>
 * <li>Viec OPEN co gio hen da qua va KHONG con don "song" nao (PENDING/INQUIRING/INVITED/TIME_CHANGED_NEEDS_RECONFIRM)
 * -> het han ngay (EXPIRED), bao Poster.</li>
 * <li>Viec GAP (Task.urgent, 2026-11-15) qua gio hen -> het han ngay du con don "song", khong co an han.</li>
 * <li>Viec co don "song" -> vao an han task_expiry_grace_hours (mac dinh 24h) ke tu gio hen: bao Poster + cac
 * Tasker dang cho DUNG 1 LAN (danh dau overdue_notified_at; Poster doi gio thi reset, xem Task.updateEditableFields),
 * Poster van doi gio/huy duoc; het an han ma chua doi gio -> EXPIRED.</li>
 * <li>Het han: don "song" chuyen CANCELLED (tai dung trang thai cua UC07 huy viec, khong them trang thai don moi),
 * kenh chat cua moi don bi dong thanh chi xem kem SYSTEM message TASK_EXPIRED, bao Poster + cac Tasker bi dong theo.</li>
 * </ul>
 * CHI quet viec OPEN - viec da ASSIGNED tro di giu nguyen, khong bao gio het han o day. Moi viec xu ly trong
 * transaction RIENG (cung mau BookingReminderJob/PaymentEscrowExpiryJob): 1 viec loi khong lam hong ca lo, va
 * event publish TRONG transaction de listener AFTER_COMMIT ben Notification chi chay khi da ghi thanh cong.
 */
@Service
public class TaskExpiryService {

    private static final Logger log = LoggerFactory.getLogger(TaskExpiryService.class);

    /** Don con "song" - cung tap voi TaskService.ACTIVE_STATUSES_ON_TASK_CANCEL (viec bi huy cung cascade dung tap nay). */
    private static final Set<TaskApplicationStatus> LIVE_STATUSES = EnumSet.of(TaskApplicationStatus.PENDING,
            TaskApplicationStatus.INQUIRING, TaskApplicationStatus.INVITED,
            TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);

    private final TaskRepository taskRepository;
    private final TaskApplicationRepository applicationRepository;
    private final ChatFacade chatFacade;
    private final AdminFacade adminFacade;
    private final ApplicationEventPublisher eventPublisher;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    public TaskExpiryService(TaskRepository taskRepository, TaskApplicationRepository applicationRepository,
            ChatFacade chatFacade, AdminFacade adminFacade, ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.taskRepository = taskRepository;
        this.applicationRepository = applicationRepository;
        this.chatFacade = chatFacade;
        this.adminFacade = adminFacade;
        this.eventPublisher = eventPublisher;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Quet 1 luot: lay moi viec OPEN co gio hen truoc bay gio roi xu ly tung viec trong transaction rieng.
     * Tra ve so viec duoc xu ly khong loi (de test/log); loi cua tung viec chi log, khong nem ra ngoai.
     */
    public int sweepOverdueTasks() {
        Instant now = clock.instant();
        List<UUID> candidateIds = taskRepository.findByStatusAndScheduledAtBefore(TaskStatus.OPEN, now).stream()
                .map(Task::getId).toList();
        int processed = 0;
        for (UUID taskId : candidateIds) {
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> processOne(taskId, now));
                processed++;
            } catch (RuntimeException ex) {
                log.error("Khong xu ly duoc viec qua gio hen {}", taskId, ex);
            }
        }
        return processed;
    }

    /**
     * Doc lai viec trong transaction (co the vua doi gio/duoc chon giua luc quet va luc xu ly) roi quyet dinh:
     * het han ngay, het han sau an han, bao qua gio hen lan dau, hoac khong lam gi.
     */
    void processOne(UUID taskId, Instant now) {
        Task task = taskRepository.findById(taskId).orElse(null);
        if (task == null || task.getStatus() != TaskStatus.OPEN || task.getScheduledAt() == null
                || !task.getScheduledAt().isBefore(now)) {
            return;
        }
        List<TaskApplication> applications = applicationRepository.findByTaskId(taskId);
        List<TaskApplication> live = applications.stream().filter(a -> LIVE_STATUSES.contains(a.getStatus())).toList();
        long graceHours = adminFacade.getTaskExpiryGraceHours();
        Instant graceEnd = task.getScheduledAt().plus(Duration.ofHours(graceHours));

        // Viec gap (2026-11-15, V115) KHONG co an han: qua gio hen la het han ngay du con don dang cho.
        if (task.isUrgent() || live.isEmpty() || !now.isBefore(graceEnd)) {
            expire(task, applications, live, now);
            return;
        }
        if (task.getOverdueNotifiedAt() == null) {
            task.markOverdueNotified(now);
            eventPublisher.publishEvent(new TaskOverdueEvent(taskId, task.getPosterId(),
                    live.stream().map(TaskApplication::getTaskerId).distinct().toList(), graceHours));
        }
    }

    /**
     * Het han: task -> EXPIRED, don "song" -> CANCELLED, dong kenh chat cua MOI don (closeChannelIfExists la
     * no-op an toan cho don khong/da dong kenh, giong TaskService.cancelTask), roi publish 1 event bao tat ca.
     */
    private void expire(Task task, List<TaskApplication> applications, List<TaskApplication> live, Instant now) {
        task.expire(now);
        for (TaskApplication application : live) {
            application.cancelBecauseTaskCancelled(now);
        }
        for (TaskApplication application : applications) {
            chatFacade.closeChannelIfExists(application.getId(), ChatSystemMessages.TASK_EXPIRED);
        }
        eventPublisher.publishEvent(new TaskExpiredEvent(task.getId(), task.getPosterId(),
                live.stream().map(TaskApplication::getTaskerId).distinct().toList()));
    }
}
