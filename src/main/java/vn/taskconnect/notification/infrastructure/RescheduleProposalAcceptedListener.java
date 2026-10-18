package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.chat.api.event.RescheduleProposalAcceptedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.RescheduleProposalAcceptedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Chat (de xuat doi lich vua duoc Dong y) va viec ghi 1 dong notification_items bao nguoi da gui de xuat - xem ADR-005. */
@Component
class RescheduleProposalAcceptedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    RescheduleProposalAcceptedListener(NotificationFacade notificationFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(RescheduleProposalAcceptedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String accepterName = userFacade.findProfile(event.accepterAccountId()).map(UserProfileSummary::fullName)
                .orElse("Đối phương");
        notificationFacade.notifyRescheduleProposalAccepted(new RescheduleProposalAcceptedNotice(
                event.proposerAccountId(), event.taskId(), event.applicationId(), taskTitle, accepterName,
                event.messageId()));
    }
}
