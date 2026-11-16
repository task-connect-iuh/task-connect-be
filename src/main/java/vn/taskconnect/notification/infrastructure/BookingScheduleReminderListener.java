package vn.taskconnect.notification.infrastructure;

import java.util.Optional;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.booking.api.event.BookingScheduleReminderDueEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.BookingScheduleReminderNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Cau noi giua su kien cua Booking (den moc nhac lich toi hom truoc ngay hen, BookingReminderJob) va viec ghi
 * 2 dong notification_items nhac ca Poster lan Tasker - xem ADR-005. Chi chay sau khi transaction danh dau
 * reminderSentAt da commit (AFTER_COMMIT), nen khong gui khi danh dau that bai.
 */
@Component
class BookingScheduleReminderListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;
    private final UserFacade userFacade;

    BookingScheduleReminderListener(NotificationFacade notificationFacade, TaskFacade taskFacade,
            UserFacade userFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
        this.userFacade = userFacade;
    }

    /** Ghep ten viec, dia chi (tu Task) va ten Tasker (tu User) roi gui nhac cho ca 2 ben. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookingScheduleReminderDueEvent event) {
        Optional<TaskSummary> task = taskFacade.findTask(event.taskId());
        String taskTitle = task.map(TaskSummary::title).orElse("một công việc");
        String addressText = task.map(TaskSummary::addressText).orElse(null);
        String taskerName = userFacade.findProfile(event.taskerId()).map(UserProfileSummary::fullName).orElse("Tasker");
        notificationFacade.notifyBookingScheduleReminder(new BookingScheduleReminderNotice(event.posterId(),
                event.taskerId(), event.taskId(), event.applicationId(), taskTitle, addressText, taskerName,
                event.scheduledAt()));
    }
}
