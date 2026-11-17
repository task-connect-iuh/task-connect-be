package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua bam "Bat dau di chuyen" toi cho lam viec. */
public record BookingTaskerStartedMovingNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle) {
}
