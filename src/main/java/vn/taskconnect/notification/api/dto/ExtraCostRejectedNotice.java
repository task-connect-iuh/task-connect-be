package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet Poster vua tu choi mot batch "Chi phi phat sinh" cua ho. */
public record ExtraCostRejectedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle,
        String posterName, long amount) {
}
