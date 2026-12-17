package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.BookingCancelledMidJobEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.BookingCancelledMidJobNotice;
import vn.taskconnect.notification.api.dto.TaskerViolationRecordedNotice;
import vn.taskconnect.task.api.TaskFacade;

/**
 * Lang nghe BookingCancelledMidJobEvent (Tasker tu huy giua chung) - quat ra 2 thong bao: Poster
 * biet booking bi huy, Tasker biet vua bi ghi nhan vi pham (V152, 2026-12-17).
 */
@Component
class BookingCancelledMidJobListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    BookingCancelledMidJobListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookingCancelledMidJobEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyBookingCancelledMidJob(new BookingCancelledMidJobNotice(
                event.posterId(), event.taskId(), event.applicationId(), taskTitle));
        notificationFacade.notifyTaskerViolationRecorded(new TaskerViolationRecordedNotice(
                event.taskerId(), event.taskId(), event.applicationId(), taskTitle,
                event.sanctioned(), event.sanctionedUntil()));
    }
}
