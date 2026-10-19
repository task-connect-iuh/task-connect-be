package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao mot ben (Poster hoac Tasker) biet cong viec vua dong (CLOSED) - goi rieng cho tung ben. */
public record TaskClosedNotice(UUID accountId, UUID taskId, String taskTitle) {
}
