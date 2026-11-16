package vn.taskconnect.notification.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Du lieu de gui email canh bao "dang nhap tu thiet bi la" toi chinh chu tai khoan.
 *
 * @param deviceLabel nhan thiet bi de doc, vd "Chrome · Windows"
 * @param ipAddress   IP luc dang nhap, null neu khong xac dinh duoc
 */
public record NewDeviceLoginNotice(UUID accountId, String recipientEmail, String deviceLabel, String ipAddress,
        Instant loggedInAt) {
}
