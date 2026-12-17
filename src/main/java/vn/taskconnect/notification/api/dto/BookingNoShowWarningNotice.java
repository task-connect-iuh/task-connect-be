package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet da qua gio hen ma chua bam "Toi da den noi" - canh bao, chua huy. */
public record BookingNoShowWarningNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle) {
}
