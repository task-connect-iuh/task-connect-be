package vn.taskconnect.matching.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.matching.service.UrgentTaskerSelector;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskUrgentNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.task.api.event.UrgentTaskPostedEvent;
import vn.taskconnect.user.api.UserFacade;

/**
 * Cau noi giua su kien "viec vua tro thanh viec gap" cua Task (2026-11-15) va viec bao Tasker: lay cac Tasker du dieu kien nang
 * luc + cong tac tu module User, de UrgentTaskerSelector loc theo ban kinh/lich ranh/trung gio va chon toi da
 * task_urgent_max_recipients nguoi gan nhat, roi ghi thong bao qua NotificationFacade - xem ADR-005. Dat o Matching (khong phai
 * Notification) vi day la logic chon nguoi phu hop, Notification chi ghi va day thong bao.
 */
@Component
class UrgentTaskPostedListener {

    private final TaskFacade taskFacade;
    private final UserFacade userFacade;
    private final BookingFacade bookingFacade;
    private final AdminFacade adminFacade;
    private final NotificationFacade notificationFacade;
    private final UrgentTaskerSelector selector;

    UrgentTaskPostedListener(TaskFacade taskFacade, UserFacade userFacade, BookingFacade bookingFacade,
            AdminFacade adminFacade, NotificationFacade notificationFacade, UrgentTaskerSelector selector) {
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
        this.bookingFacade = bookingFacade;
        this.adminFacade = adminFacade;
        this.notificationFacade = notificationFacade;
        this.selector = selector;
    }

    /**
     * Sau commit: doc lai viec (co the da bi huy/giao/doi gio ngay sau do - chi bao khi con OPEN), chon nguoi nhan roi ghi 1
     * thong bao cho tung nguoi. Tasker trung gio voi viec da nhan khac bi bo qua (khop dieu kien chan khi Poster chon).
     */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(UrgentTaskPostedEvent event) {
        TaskSummary task = taskFacade.findTask(event.taskId()).orElse(null);
        if (task == null || task.status() != TaskStatus.OPEN) {
            return;
        }
        var recipients = selector.select(task, userFacade.findUrgentTaskerCandidates(event.categoryId()), event.posterId(),
                taskerId -> !bookingFacade.findScheduleConflicts(taskerId, task.scheduledAt(), task.id()).isEmpty(),
                (int) adminFacade.getTaskUrgentMaxRecipients());
        for (var taskerId : recipients) {
            notificationFacade.notifyTaskUrgent(new TaskUrgentNotice(taskerId, task.id(), task.title(), task.scheduledAt()));
        }
    }
}
