package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.chat.api.event.RescheduleProposalRejectedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.RescheduleProposalRejectedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Chat (de xuat doi lich vua bi Tu choi) va viec ghi 1 dong notification_items bao nguoi da gui de xuat - xem ADR-005. */
@Component
class RescheduleProposalRejectedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    RescheduleProposalRejectedListener(NotificationFacade notificationFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(RescheduleProposalRejectedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String rejecterName = userFacade.findProfile(event.rejecterAccountId()).map(UserProfileSummary::fullName)
                .orElse("Đối phương");
        notificationFacade.notifyRescheduleProposalRejected(new RescheduleProposalRejectedNotice(
                event.proposerAccountId(), event.taskId(), event.applicationId(), taskTitle, rejecterName,
                event.messageId()));
    }
}
