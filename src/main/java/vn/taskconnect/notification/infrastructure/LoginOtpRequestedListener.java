package vn.taskconnect.notification.infrastructure;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.taskconnect.auth.api.event.LoginOtpRequestedEvent;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.EmailOtpMessage;

/**
 * Gui ma OTP dang nhap buoc 2 (xac thuc hai lop qua email, V109). Cung dieu kien AFTER_COMMIT + @Async nhu
 * EmailVerificationRequestedListener - thu thach chi ton tai sau khi transaction login() commit.
 */
@Component
class LoginOtpRequestedListener {

    private final NotificationFacade notificationFacade;

    LoginOtpRequestedListener(NotificationFacade notificationFacade) {
        this.notificationFacade = notificationFacade;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(LoginOtpRequestedEvent event) {
        notificationFacade.sendLoginOtp(new EmailOtpMessage(
                event.accountId(), event.email(), event.otp(), event.validFor()));
    }
}
