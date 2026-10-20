package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.chat.api.event.RescheduleProposalCreatedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.RescheduleProposalCreatedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Chat (co de xuat doi lich moi) va viec ghi 1 dong notification_items bao ben con lai - xem ADR-005. */
@Component
class RescheduleProposalCreatedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    RescheduleProposalCreatedListener(NotificationFacade notificationFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(RescheduleProposalCreatedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String proposerName = userFacade.findProfile(event.proposerAccountId()).map(UserProfileSummary::fullName)
                .orElse("Đối phương");
        notificationFacade.notifyRescheduleProposalCreated(new RescheduleProposalCreatedNotice(
                event.recipientAccountId(), event.taskId(), event.applicationId(), taskTitle, proposerName,
                event.messageId()));
    }
}
