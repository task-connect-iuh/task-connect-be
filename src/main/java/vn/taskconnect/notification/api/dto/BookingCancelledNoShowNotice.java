package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet booking vua bi huy vi Tasker khong den dung gio hen. */
public record BookingCancelledNoShowNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle) {
}
