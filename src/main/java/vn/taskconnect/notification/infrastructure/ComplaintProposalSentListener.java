package vn.taskconnect.notification.infrastructure;

import java.util.UUID;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.complaint.api.event.ComplaintProposalSentEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.dto.ComplaintProposalReceivedNotice;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/** Cau noi giua su kien 1 ben vua gui de xuat thuong luong trong khieu nai va viec ghi 1 dong notification_items bao ben con lai - xem ADR-005. */
@Component
class ComplaintProposalSentListener {

    private final NotificationFacade notificationFacade;
    private final UserFacade userFacade;

    ComplaintProposalSentListener(NotificationFacade notificationFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ComplaintProposalSentEvent event) {
        UUID recipientId = event.senderIsPoster() ? event.taskerId() : event.posterId();
        NotificationRecipientRole recipientRole = event.senderIsPoster() ? NotificationRecipientRole.TASKER
                : NotificationRecipientRole.POSTER;
        String senderName = userFacade.findProfile(event.senderId()).map(UserProfileSummary::fullName)
                .orElse("Đối phương");
        notificationFacade.notifyComplaintProposalReceived(new ComplaintProposalReceivedNotice(recipientId,
                recipientRole, event.complaintId(), senderName, event.isRedoOffer(), event.amount()));
    }
}
