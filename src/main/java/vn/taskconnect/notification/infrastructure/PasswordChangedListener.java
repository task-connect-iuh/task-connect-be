package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.auth.api.event.PasswordChangedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.PasswordChangedNotice;

/**
 * Cau noi giua su kien cua Auth (mat khau vua duoc doi) va viec gui mail canh bao cua Notification.
 * Cung dieu kien AFTER_COMMIT + @Async nhu EmailChangedListener - xem Javadoc
 * EmailVerificationRequestedListener de biet ly do.
 */
@Component
class PasswordChangedListener {

    private final NotificationFacade notificationFacade;

    PasswordChangedListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(PasswordChangedEvent event) {
        notificationFacade.sendPasswordChangedNotice(new PasswordChangedNotice(event.accountId(), event.email()));
    }
}
