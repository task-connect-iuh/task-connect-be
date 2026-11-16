package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskExpiredNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskExpiredEvent;

/** Cau noi giua su kien "viec tu dong het han" cua Task (2026-11-13) va viec ghi notification_items bao Poster + cac Tasker con don bi dong theo - xem ADR-005. */
@Component
class TaskExpiredListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskExpiredListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    /** Sau commit cua job quet: bao Poster roi tung Tasker co don bi dong theo viec het han. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskExpiredEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskExpired(new TaskExpiredNotice(event.posterId(), event.taskId(), taskTitle, true));
        for (var taskerId : event.applicantTaskerIds()) {
            notificationFacade.notifyTaskExpired(new TaskExpiredNotice(taskerId, event.taskId(), taskTitle, false));
        }
    }
}
