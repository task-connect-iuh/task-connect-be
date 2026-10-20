package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet cong viec cua ho vua bi Admin tu choi sau khi hau kiem. */
public record TaskRejectedByAdminNotice(UUID posterId, UUID taskId, String taskTitle) {
}
