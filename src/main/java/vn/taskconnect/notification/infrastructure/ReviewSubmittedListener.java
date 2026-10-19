package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.ReviewReceivedNotice;
import vn.taskconnect.review.api.event.ReviewSubmittedEvent;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Cau noi giua su kien cua Review (1 ben vua gui danh gia) va viec ghi 1 dong notification_items
 * bao revieweeId - xem ADR-005. Chay du khi danh gia con HIDDEN (chua cong khai), xem Javadoc
 * ReviewReceivedNotice.
 */
@Component
class ReviewSubmittedListener {

    private final NotificationFacade notificationFacade;
    private final UserFacade userFacade;

    ReviewSubmittedListener(NotificationFacade notificationFacade, UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.userFacade = userFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ReviewSubmittedEvent event) {
        String reviewerName = userFacade.findProfile(event.reviewerId()).map(UserProfileSummary::fullName)
                .orElse("Một người dùng");
        notificationFacade.notifyReviewReceived(
                new ReviewReceivedNotice(event.revieweeId(), event.applicationId(), reviewerName));
    }
}
