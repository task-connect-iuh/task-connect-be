package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedByAdminNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskApplicationRejectedByAdminEvent;

/** Cau noi giua su kien cua Task (don con active bi anh huong khi Admin tu choi ca cong viec) va trung tam thong bao bao Tasker - xem ADR-005. */
@Component
class TaskApplicationRejectedByAdminListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskApplicationRejectedByAdminListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskApplicationRejectedByAdminEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskApplicationRejectedByAdmin(new TaskApplicationRejectedByAdminNotice(
                event.taskerId(), event.taskId(), event.applicationId(), taskTitle));
    }
}
