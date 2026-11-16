package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.auth.api.event.NewDeviceLoginEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.NewDeviceLoginNotice;

/**
 * Cau noi giua su kien cua Auth (dang nhap tu thiet bi la) va viec gui mail canh bao cua Notification. Cung dieu
 * kien AFTER_COMMIT + @Async nhu PasswordChangedListener - xem Javadoc EmailVerificationRequestedListener de biet ly
 * do (khong gui mail neu dang nhap bi rollback, SMTP khong nam trong transaction dang nhap).
 */
@Component
class NewDeviceLoginListener {

    private final NotificationFacade notificationFacade;

    NewDeviceLoginListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    /** Doi su kien dang nhap tu thiet bi la cua Auth sang yeu cau gui email canh bao cua Notification. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(NewDeviceLoginEvent event) {
        notificationFacade.sendNewDeviceLoginNotice(new NewDeviceLoginNotice(
                event.accountId(), event.email(), event.deviceLabel(), event.ipAddress(), event.loggedInAt()));
    }
}
