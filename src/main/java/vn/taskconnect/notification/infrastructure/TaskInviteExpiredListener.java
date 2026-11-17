package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.TaskInviteExpiredEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Cau noi giua su kien cua Task (loi moi truc tiep tu dong het han) va 1 dong
 * notification_items bao Poster - xem ADR-005. Nguon phat la tien trinh nen
 * InviteExpirySweeperJob, khong phai mot request HTTP: mot vong quet co the phat NHIEU su kien
 * cung luc, moi su kien ghi 1 dong thong bao rieng (dung nhu cach cascade REJECTED_AUTO lam).
 */
@Component
class TaskInviteExpiredListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    TaskInviteExpiredListener(NotificationFacade notificationFacade, TaskFacade taskFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(TaskInviteExpiredEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String taskerName = userFacade.findProfile(event.taskerId()).map(UserProfileSummary::fullName)
                .orElse("một Tasker");
        notificationFacade.notifyTaskInviteExpired(new TaskInviteNotice(event.posterId(), null, event.taskId(),
                event.applicationId(), taskTitle, taskerName));
    }
}
