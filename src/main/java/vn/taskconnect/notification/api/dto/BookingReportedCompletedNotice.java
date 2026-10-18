package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua bam "Bao da xong", dang cho nghiem thu. */
public record BookingReportedCompletedNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle) {
}
