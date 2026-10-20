package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.TaskClosedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskClosedNotice;
import vn.taskconnect.task.api.TaskFacade;

/** Cau noi giua su kien cua Booking (cong viec vua dong sau khi ca hai da danh gia) va trung tam thong bao - bao CA HAI ben, xem ADR-005. */
@Component
class TaskClosedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskClosedListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskClosedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskClosed(new TaskClosedNotice(event.posterId(), event.taskId(), taskTitle));
        notificationFacade.notifyTaskClosed(new TaskClosedNotice(event.taskerId(), event.taskId(), taskTitle));
    }
}
