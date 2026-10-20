package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet cong viec ho dang co don ung tuyen con "song" vua bi Admin tu choi. */
public record TaskApplicationRejectedByAdminNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle) {
}
