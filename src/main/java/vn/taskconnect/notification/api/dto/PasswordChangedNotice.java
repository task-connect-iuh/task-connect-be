package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de gui email canh bao "mat khau vua duoc doi" toi chinh chu tai khoan. */
public record PasswordChangedNotice(UUID accountId, String recipientEmail) {
}
