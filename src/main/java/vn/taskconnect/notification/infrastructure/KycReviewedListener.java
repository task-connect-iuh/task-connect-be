package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.KycApprovedNotice;
import vn.taskconnect.notification.api.dto.KycRejectedNotice;
import vn.taskconnect.user.api.event.KycApprovedEvent;
import vn.taskconnect.user.api.event.KycRejectedEvent;

/** Cau noi giua su kien cua User (Admin vua duyet/tu choi KYC) va viec ghi 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class KycReviewedListener {

    private final NotificationFacade notificationFacade;

    KycReviewedListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    /** Admin vua duyet KYC - ghi thong bao "da duoc duyet" cho Tasker. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(KycApprovedEvent event) {
        notificationFacade.notifyKycApproved(new KycApprovedNotice(event.accountId()));
    }

    /** Admin vua tu choi KYC - ghi thong bao "bi tu choi" kem ly do cho Tasker. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(KycRejectedEvent event) {
        notificationFacade.notifyKycRejected(new KycRejectedNotice(event.accountId(), event.rejectionReason()));
    }
}
