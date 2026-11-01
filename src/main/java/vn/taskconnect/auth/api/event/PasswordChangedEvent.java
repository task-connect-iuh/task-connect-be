package vn.taskconnect.auth.api.event;

import java.util.UUID;

/**
 * Mat khau tai khoan vua duoc doi thanh cong (AuthService.changePassword() khi da dang nhap, hoac
 * AuthService.resetPassword() qua OTP quen mat khau) - Notification lang nghe de gui email canh bao
 * "mat khau vua duoc doi" toi chinh chu (yeu cau nguoi dung 2026-10-28), de nguoi dung biet neu
 * khong phai ho thuc hien. Chi mang dia chi email (khong co mat khau/hash nao) - van che trong
 * toString() theo cung nguyen tac voi EmailChangedEvent.
 */
public record PasswordChangedEvent(UUID accountId, String email) {

    @Override
    public String toString() {
        return "PasswordChangedEvent[accountId=" + accountId + ", email=***]";
    }
}
