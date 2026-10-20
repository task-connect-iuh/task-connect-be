package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskCancelledNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskCancelledEvent;

/** Cau noi giua su kien cua Task (don ung tuyen bi huy theo vi Poster huy ca cong viec, UC07) va viec ghi 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class TaskCancelledListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskCancelledListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskCancelledEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskCancelled(new TaskCancelledNotice(event.taskerId(), event.taskId(), taskTitle));
    }
}
