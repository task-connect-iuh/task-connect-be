package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua chap nhan loi moi truc tiep cua minh. */
public record TaskerInviteAcceptedNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle,
        String taskerName) {
}
