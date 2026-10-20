package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedAutoNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskApplicationRejectedAutoEvent;

/** Cau noi giua su kien cua Task (don thua tu dong REJECTED_AUTO khi Poster chon nguoi khac, UC11) va trung tam thong bao bao Tasker - xem ADR-005. */
@Component
class TaskApplicationRejectedAutoListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    TaskApplicationRejectedAutoListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskApplicationRejectedAutoEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyTaskApplicationRejectedAuto(new TaskApplicationRejectedAutoNotice(
                event.taskerId(), event.taskId(), event.applicationId(), taskTitle));
    }
}
