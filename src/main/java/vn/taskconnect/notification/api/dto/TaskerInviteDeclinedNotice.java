package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua tu choi loi moi truc tiep cua minh. */
public record TaskerInviteDeclinedNotice(UUID posterId, UUID taskId, String taskTitle, String taskerName) {
}
