package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua bam "Toi da den noi". */
public record BookingTaskerArrivedNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle) {
}
