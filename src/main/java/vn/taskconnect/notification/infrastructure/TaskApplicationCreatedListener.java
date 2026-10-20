package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskApplicationCreatedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskApplicationCreatedEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Cau noi giua su kien cua Task (co Tasker vua ung tuyen) va viec ghi 1 dong notification_items
 * bao Poster - xem ADR-005. Mirror TaskerInviteCreatedListener ve cach doc them du lieu hien thi
 * (taskTitle/applicantName) qua Facade cong khai, vi payload su kien chi mang UUID (rule 13).
 */
@Component
class TaskApplicationCreatedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    TaskApplicationCreatedListener(NotificationFacade notificationFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskApplicationCreatedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String applicantName = userFacade.findProfile(event.taskerId()).map(UserProfileSummary::fullName)
                .orElse("Một Tasker");
        notificationFacade.notifyTaskApplicationCreated(new TaskApplicationCreatedNotice(event.posterId(),
                event.taskId(), event.applicationId(), taskTitle, applicantName));
    }
}
