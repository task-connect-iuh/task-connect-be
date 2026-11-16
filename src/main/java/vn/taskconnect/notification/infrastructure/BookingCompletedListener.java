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
 * Cau noi giua su kien cua Booking (Poster vua xac nhan hoan tat) va trung tam thong bao - xem ADR-005.
 * 2026-11-08: Tasker chi nhan 1 thong bao "nguoi dang da xac nhan hoan tat" (don tra tien mat kem nop phi nen
 * tang + danh gia, don giu tien kem danh gia) + "nhan tien" RIENG cho don giu tien; Poster nhan "duoc moi danh
 * gia". Don tra tien mat cung duoc phat su kien (truoc day khong ai nhan thong bao nao).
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
        notificationFacade.notifyBookingCompleted(new BookingCompletedNotice(event.taskerId(), event.taskId(),
                event.applicationId(), taskTitle, event.platformFeeAmount(), event.platformFeeDueAt()));
        if (!event.cashPayment()) {
            notificationFacade.notifyPaymentReleased(new PaymentReleasedNotice(event.taskerId(), event.taskId(),
                    event.applicationId(), taskTitle, event.taskerNetAmount()));
        }
        notificationFacade.notifyReviewInvited(
                new ReviewInvitedNotice(event.posterId(), event.taskId(), event.applicationId(), taskTitle));
    }
}
