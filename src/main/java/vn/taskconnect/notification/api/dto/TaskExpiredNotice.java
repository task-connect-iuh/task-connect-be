package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao 1 nguoi (Poster hoac Tasker) biet viec vua tu dong het han (2026-11-13). forPoster chi doi cau chu huong dan. */
public record TaskExpiredNotice(UUID recipientAccountId, UUID taskId, String taskTitle, boolean forPoster) {
}
