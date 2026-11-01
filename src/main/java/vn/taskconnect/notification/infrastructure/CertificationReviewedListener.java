package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.CertificationApprovedNotice;
import vn.taskconnect.notification.api.dto.CertificationRejectedNotice;
import vn.taskconnect.user.api.event.CertificationApprovedEvent;
import vn.taskconnect.user.api.event.CertificationRejectedEvent;

/** Cau noi giua su kien cua User (Admin vua duyet/tu choi chung chi) va viec ghi 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class CertificationReviewedListener {

    private final NotificationFacade notificationFacade;

    CertificationReviewedListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    /** Admin vua duyet chung chi - ghi thong bao "da duoc duyet" cho Tasker. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(CertificationApprovedEvent event) {
        notificationFacade.notifyCertificationApproved(
                new CertificationApprovedNotice(event.accountId(), event.categoryName()));
    }

    /** Admin vua tu choi chung chi - ghi thong bao "bi tu choi" kem ly do cho Tasker. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(CertificationRejectedEvent event) {
        notificationFacade.notifyCertificationRejected(
                new CertificationRejectedNotice(event.accountId(), event.categoryName(), event.rejectionReason()));
    }
}
