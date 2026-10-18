package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Tasker biet don ung tuyen cua ho tu dong dong vi Poster da chon mot ung vien khac. */
public record TaskApplicationRejectedAutoNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle) {
}
