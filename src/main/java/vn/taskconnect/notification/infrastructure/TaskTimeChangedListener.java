package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskTimeChangedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskTimeChangedEvent;

/** Cau noi giua su kien cua Task (don PENDING chuyen TIME_CHANGED_NEEDS_RECONFIRM vi Poster doi "Thoi gian mong muon", UC07 Tier 3) va viec ghi 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class TaskTimeChangedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskTimeChangedListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskTimeChangedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskTimeChangedNeedsReconfirm(new TaskTimeChangedNotice(event.taskerId(),
                event.taskId(), event.applicationId(), taskTitle, event.timeWasNegotiable()));
    }
}
