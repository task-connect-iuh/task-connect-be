package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.chat.api.event.RescheduleProposalExpiredEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.RescheduleProposalExpiredNotice;
import vn.taskconnect.task.api.TaskFacade;

/** Cau noi giua su kien cua Chat (de xuat doi lich tu het han) va viec ghi 1 dong notification_items bao nguoi da gui de xuat - xem ADR-005. */
@Component
class RescheduleProposalExpiredListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    RescheduleProposalExpiredListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    /** Lay ten viec roi goi NotificationFacade; chay sau khi transaction cua job quet commit (AFTER_COMMIT) tren executor thong bao. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(RescheduleProposalExpiredEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyRescheduleProposalExpired(new RescheduleProposalExpiredNotice(
                event.proposerAccountId(), event.otherPartyAccountId(), event.taskId(), event.applicationId(),
                taskTitle, event.messageId()));
    }
}
