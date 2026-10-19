package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskRejectedByAdminNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskRejectedByAdminEvent;

/** Cau noi giua su kien cua Task (Admin vua tu choi mot cong viec dang hau kiem) va trung tam thong bao bao Poster - xem ADR-005. */
@Component
class TaskRejectedByAdminListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskRejectedByAdminListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskRejectedByAdminEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskRejectedByAdmin(
                new TaskRejectedByAdminNotice(event.posterId(), event.taskId(), taskTitle));
    }
}
