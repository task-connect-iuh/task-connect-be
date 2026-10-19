package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de moi mot ben (Poster hoac Tasker) gui danh gia hai chieu sau khi nghiem thu - goi rieng cho tung ben. */
public record ReviewInvitedNotice(UUID accountId, UUID taskId, UUID applicationId, String taskTitle) {
}
