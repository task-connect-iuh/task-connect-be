package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.EscrowPaymentExpiredNotice;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.event.EscrowPaymentExpiredEvent;

/**
 * Cau noi giua su kien cua Task (booking PENDING_ESCROW vua bi huy vi het han chuyen khoan giu
 * tien) va viec ghi 1 dong notification_items bao Poster - xem ADR-005. Truoc day luong nay hoan
 * toan im lang: Poster dong tab thanh toan roi thi khong co gi noi cho ho biet lich hen da bi huy.
 */
@Component
class EscrowPaymentExpiredListener {

    private final NotificationFacade notificationFacade;
    private final TaskFacade taskFacade;

    EscrowPaymentExpiredListener(NotificationFacade notificationFacade, TaskFacade taskFacade) {
        this.notificationFacade = notificationFacade;
        this.taskFacade = taskFacade;
    }

    /** Doc tieu de task de thong bao doc duoc, roi ghi thong bao cho Poster sau khi transaction huy booking da commit. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(EscrowPaymentExpiredEvent event) {
        String taskTitle = taskFacade.findTask(event.taskId()).map(t -> t.title()).orElse("một công việc");
        notificationFacade.notifyEscrowPaymentExpired(new EscrowPaymentExpiredNotice(event.posterId(),
                event.taskId(), event.applicationId(), taskTitle));
    }
}
