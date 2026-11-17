package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.complaint.api.event.ComplaintFiledEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.ComplaintFiledNotice;

/** Cau noi giua su kien Poster vua mo 1 khieu nai va viec ghi 1 dong notification_items bao Tasker bi khieu nai - xem ADR-005. */
@Component
class ComplaintFiledListener {

    private final NotificationFacade notificationFacade;

    ComplaintFiledListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ComplaintFiledEvent event) {
        notificationFacade.notifyComplaintFiled(new ComplaintFiledNotice(event.taskerId(), event.complaintId()));
    }
}
