package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.BookingNoShowWarningEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.BookingNoShowWarningNotice;
import vn.taskconnect.task.api.TaskFacade;

/** Lang nghe BookingNoShowWarningEvent (BookingNoShowWarningJob) de canh bao Tasker (V152, 2026-12-17). */
@Component
class BookingNoShowWarningListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    BookingNoShowWarningListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookingNoShowWarningEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyBookingNoShowWarning(new BookingNoShowWarningNotice(
                event.taskerId(), event.taskId(), event.applicationId(), taskTitle));
    }
}
