package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskInviteDeclinedEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Task (Tasker vua tu choi loi moi truc tiep) va 1 dong notification_items bao Poster - xem ADR-005. */
@Component
class TaskInviteDeclinedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    TaskInviteDeclinedListener(NotificationFacade notificationFacade, TaskFacade taskFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskInviteDeclinedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String taskerName = userFacade.findProfile(event.taskerId()).map(UserProfileSummary::fullName)
                .orElse("Một Tasker");
        notificationFacade.notifyTaskInviteDeclined(new TaskInviteNotice(event.posterId(), null, event.taskId(),
                event.applicationId(), taskTitle, taskerName));
    }
}
