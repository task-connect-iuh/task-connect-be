package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.chat.api.event.PriceProposalCreatedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.PriceProposalCreatedNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien cua Chat (co de xuat gia moi) va viec ghi 1 dong notification_items bao ben con lai - xem ADR-005. */
@Component
class PriceProposalCreatedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    PriceProposalCreatedListener(NotificationFacade notificationFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(PriceProposalCreatedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        String proposerName = userFacade.findProfile(event.proposerAccountId()).map(UserProfileSummary::fullName)
                .orElse("Đối phương");
        notificationFacade.notifyPriceProposalCreated(new PriceProposalCreatedNotice(event.recipientAccountId(),
                event.taskId(), event.applicationId(), taskTitle, proposerName, event.amount(), event.messageId()));
    }
}
