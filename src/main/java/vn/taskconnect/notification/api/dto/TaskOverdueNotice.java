package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao 1 nguoi biet viec da qua gio hen va dang trong an han (2026-11-13). forPoster = true thi la
 * Poster (nhac doi gio/huy truoc khi viec tu dong), false thi la Tasker dang cho (chi thong tin).
 */
public record TaskOverdueNotice(UUID recipientAccountId, UUID taskId, String taskTitle, boolean forPoster, long graceHours) {
}
