package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet Poster vua xac nhan hoan tat (nghiem thu) cong viec. */
public record BookingCompletedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle) {
}
