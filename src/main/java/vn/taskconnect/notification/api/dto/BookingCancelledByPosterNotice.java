package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet Poster vua huy 1 booking dang CONFIRMED truoc gio hen. */
public record BookingCancelledByPosterNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle) {
}
