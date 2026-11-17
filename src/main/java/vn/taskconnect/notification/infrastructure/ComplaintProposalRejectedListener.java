package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.complaint.api.event.ComplaintProposalRejectedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.dto.ComplaintProposalRejectedNotice;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien 1 de xuat thuong luong vua bi Tu choi va viec ghi 1 dong notification_items bao nguoi da gui de xuat - xem ADR-005. */
@Component
class ComplaintProposalRejectedListener {

    private final NotificationFacade notificationFacade;
    private final UserFacade userFacade;

    ComplaintProposalRejectedListener(NotificationFacade notificationFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ComplaintProposalRejectedEvent event) {
        NotificationRecipientRole recipientRole = event.proposerIsPoster() ? NotificationRecipientRole.POSTER
                : NotificationRecipientRole.TASKER;
        String rejecterName = userFacade.findProfile(event.rejecterAccountId()).map(UserProfileSummary::fullName)
                .orElse("Đối phương");
        notificationFacade.notifyComplaintProposalRejected(new ComplaintProposalRejectedNotice(
                event.proposerAccountId(), recipientRole, event.complaintId(), rejecterName));
    }
}
