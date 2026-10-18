package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet don ung tuyen cua ho vua bi Poster tu choi thu cong. */
public record TaskApplicationRejectedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle,
        String posterName) {
}
