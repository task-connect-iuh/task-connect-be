package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao trong app cho Tasker biet ho vua duoc Poster moi truc tiep lam mot cong viec. */
public record TaskerInviteReceivedNotice(UUID taskerId, UUID taskId, String taskTitle) {
}
