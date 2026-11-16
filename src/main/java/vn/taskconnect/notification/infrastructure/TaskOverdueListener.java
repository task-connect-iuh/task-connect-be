package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskOverdueNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskOverdueEvent;

/** Cau noi giua su kien "viec qua gio hen, bat dau an han" cua Task (2026-11-13) va viec ghi notification_items bao Poster + cac Tasker dang cho - xem ADR-005. */
@Component
class TaskOverdueListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskOverdueListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    /** Sau commit cua job quet: bao Poster (nhac doi gio/huy) roi tung Tasker dang cho (chi thong tin). */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskOverdueEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskOverdue(
                new TaskOverdueNotice(event.posterId(), event.taskId(), taskTitle, true, event.graceHours()));
        for (var taskerId : event.applicantTaskerIds()) {
            notificationFacade.notifyTaskOverdue(
                    new TaskOverdueNotice(taskerId, event.taskId(), taskTitle, false, event.graceHours()));
        }
    }
}
