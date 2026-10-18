package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet vua duoc Poster chon lam mot cong viec (UC11). */
public record TaskAssignedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle) {
}
