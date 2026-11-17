package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.ExtraCostApprovedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.ExtraCostApprovedEvent;

/** Cau noi giua su kien cua Task (1 batch Chi phi phat sinh vua duoc duyet) va viec ghi 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class ExtraCostApprovedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    ExtraCostApprovedListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ExtraCostApprovedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyExtraCostApproved(new ExtraCostApprovedNotice(event.taskerId(), event.taskId(),
                event.applicationId(), taskTitle, event.minAmount(), event.maxAmount()));
    }
}
