package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.complaint.api.event.ComplaintVerdictGivenEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.dto.ComplaintVerdictGivenNotice;

/** Cau noi giua su kien Admin vua ra ket luan khieu nai va viec ghi 2 dong notification_items (1/ben Poster+Tasker) - xem ADR-005. */
@Component
class ComplaintVerdictGivenListener {

    private final NotificationFacade notificationFacade;

    ComplaintVerdictGivenListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ComplaintVerdictGivenEvent event) {
        notificationFacade.notifyComplaintVerdictGiven(new ComplaintVerdictGivenNotice(event.posterId(),
                NotificationRecipientRole.POSTER, event.complaintId(), event.verdictType(), event.refundAmount()));
        notificationFacade.notifyComplaintVerdictGiven(new ComplaintVerdictGivenNotice(event.taskerId(),
                NotificationRecipientRole.TASKER, event.complaintId(), event.verdictType(), event.refundAmount()));
    }
}
