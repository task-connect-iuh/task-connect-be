package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.BookingCompletedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.BookingCompletedNotice;
import vn.taskconnect.notification.api.dto.PaymentReleasedNotice;
import vn.taskconnect.notification.api.dto.ReviewInvitedNotice;
import vn.taskconnect.task.api.TaskFacade;

/**
 * Cau noi giua su kien cua Booking (Poster vua nghiem thu VA giai ngan that da xong) va trung
 * tam thong bao - xem ADR-005. 1 su kien nay quat ra 4 loi goi NotificationFacade: "da nghiem
 * thu" + "nhan tien" cho Tasker, "duoc moi danh gia" cho CA HAI ben (Poster lan Tasker).
 */
@Component
class BookingCompletedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    BookingCompletedListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookingCompletedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyBookingCompleted(
                new BookingCompletedNotice(event.taskerId(), event.taskId(), event.applicationId(), taskTitle));
        notificationFacade.notifyPaymentReleased(new PaymentReleasedNotice(event.taskerId(), event.taskId(),
                event.applicationId(), taskTitle, event.taskerNetAmount()));
        notificationFacade.notifyReviewInvited(
                new ReviewInvitedNotice(event.posterId(), event.taskId(), event.applicationId(), taskTitle));
        notificationFacade.notifyReviewInvited(
                new ReviewInvitedNotice(event.taskerId(), event.taskId(), event.applicationId(), taskTitle));
    }
}
