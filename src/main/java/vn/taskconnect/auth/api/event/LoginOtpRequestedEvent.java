package vn.taskconnect.auth.api.event;

import java.time.Duration;
import java.util.UUID;

/**
 * Yeu cau gui ma OTP dang nhap buoc 2 (xac thuc hai lop qua email, V109). Su kien Spring noi bo, cung deviation co
 * chu y voi PasswordResetRequestedEvent (payload mang email + OTP vi day chinh la noi dung can gui) - toString() che
 * ca hai truong nhay cam.
 */
public record LoginOtpRequestedEvent(UUID accountId, String email, String otp, Duration validFor) {

    @Override
    public String toString() {
        return "LoginOtpRequestedEvent[accountId=" + accountId + ", email=***, otp=***]";
    }
}
