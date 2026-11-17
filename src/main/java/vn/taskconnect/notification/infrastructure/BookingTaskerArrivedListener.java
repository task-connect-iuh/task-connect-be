package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.BookingTaskerArrivedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.BookingTaskerArrivedNotice;
import vn.taskconnect.task.api.TaskFacade;

/** Cau noi giua su kien cua Booking (Tasker vua den noi) va viec ghi 1 dong notification_items bao Poster - xem ADR-005. */
@Component
class BookingTaskerArrivedListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    BookingTaskerArrivedListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookingTaskerArrivedEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyBookingTaskerArrived(
                new BookingTaskerArrivedNotice(event.posterId(), event.taskId(), event.applicationId(), taskTitle));
    }
}
