package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.BookingCancelledByPosterEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.BookingCancelledByPosterNotice;
import vn.taskconnect.task.api.TaskFacade;

/** Cau noi giua su kien cua Booking (Poster vua huy lich hen) va viec ghi 1 dong notification_items bao Tasker - xem ADR-005. */
@Component
class BookingCancelledByPosterListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    BookingCancelledByPosterListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookingCancelledByPosterEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyBookingCancelledByPoster(
                new BookingCancelledByPosterNotice(event.taskerId(), event.taskId(), event.applicationId(),
                        taskTitle));
    }
}
