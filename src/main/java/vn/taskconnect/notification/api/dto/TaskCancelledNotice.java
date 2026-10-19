package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao mot Tasker biet don ung tuyen cua ho vua bi huy theo vi Poster huy ca cong viec (UC07). */
public record TaskCancelledNotice(UUID taskerId, UUID taskId, String taskTitle) {
}
