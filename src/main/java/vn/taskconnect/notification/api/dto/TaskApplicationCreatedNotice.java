package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet vua co Tasker ung tuyen cong viec cua ho. */
public record TaskApplicationCreatedNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle,
        String applicantName) {
}
