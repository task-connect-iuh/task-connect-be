package vn.taskconnect.auth.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Tai khoan vua dang nhap thanh cong tu mot thiet bi chua tung dung (AuthNewDeviceDetector) va chu tai khoan dang
 * bat "Email canh bao khi co dang nhap la" - Notification lang nghe de gui email canh bao (yeu cau nguoi dung
 * 2026-11-10). Chi mang thong tin hien thi (khong co token/mat khau); email che trong toString() cung nguyen tac voi
 * PasswordChangedEvent.
 *
 * @param deviceLabel nhan thiet bi de doc, vd "Chrome · Windows"
 * @param ipAddress   IP luc dang nhap, null neu khong xac dinh duoc
 */
public record NewDeviceLoginEvent(UUID accountId, String email, String deviceLabel, String ipAddress,
        Instant loggedInAt) {

    @Override
    public String toString() {
        return "NewDeviceLoginEvent[accountId=" + accountId + ", email=***, deviceLabel=" + deviceLabel + "]";
    }
}
