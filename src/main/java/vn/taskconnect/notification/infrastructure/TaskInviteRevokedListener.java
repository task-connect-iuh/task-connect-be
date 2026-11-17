package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskInviteRevokedEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Task (Poster tu thu hoi loi moi) va 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class TaskInviteRevokedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    TaskInviteRevokedListener(NotificationFacade notificationFacade, TaskFacade taskFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskInviteRevokedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String posterName = userFacade.findProfile(event.posterId()).map(UserProfileSummary::fullName)
                .orElse("Người đăng việc");
        notificationFacade.notifyTaskInviteRevoked(new TaskInviteNotice(event.taskerId(), null, event.taskId(),
                event.applicationId(), taskTitle, posterName));
    }
}
