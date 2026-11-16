package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua gui mot batch "Chi phi phat sinh" can duyet. */
public record ExtraCostSubmittedNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle,
        String taskerName, long amount) {
}
