package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet tien vua duoc giai ngan that vao vi cua ho. */
public record PaymentReleasedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle, long amount) {
}
